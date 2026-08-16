package com.alexkruppy.gateway;

import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.PaymentIntentSpringRepository;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.OutboxSpringRepository;
import com.alexkruppy.mockpsp.MockPspServer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PaymentFlowIT {

    private static final String TOPIC = "payment-events";
    private static final String MERCHANT = "merchant-1";
    private static final String SECRET = "test-secret";

    static final MockPspServer MOCK_PSP = MockPspServer.builder()
            .port(0)
            .webhookSecret(SECRET)
            .build();

    static {
        try {
            MOCK_PSP.start();
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        String pspBase = "http://localhost:" + MOCK_PSP.port();
        psp(registry, 0, "mock-a", pspBase, "SYNC_APPROVE");
        psp(registry, 1, "mock-b", pspBase, "FAIL");
        psp(registry, 2, "mock-c", pspBase, "SYNC_DECLINE");
        psp(registry, 3, "mock-d", pspBase, "ASYNC_WEBHOOK");
        psp(registry, 4, "mock-t", pspBase, "TIMEOUT");
        registry.add("gateway.outbox.poll-interval", () -> "300ms");
        registry.add("gateway.outbox.backoff", () -> "1s");
        registry.add("gateway.psp-call.timeout", () -> "800ms");
        registry.add("gateway.psp-call.retry-initial-backoff", () -> "50ms");
    }

    private static void psp(DynamicPropertyRegistry registry, int index, String id, String baseUrl, String behavior) {
        registry.add("gateway.psps[" + index + "].id", () -> id);
        registry.add("gateway.psps[" + index + "].base-url", () -> baseUrl);
        registry.add("gateway.psps[" + index + "].webhook-secret", () -> SECRET);
        registry.add("gateway.psps[" + index + "].mock-behavior", () -> behavior);
    }

    @LocalServerPort
    int serverPort;

    @Autowired
    TestRestTemplate rest;

    @Autowired
    PaymentIntentSpringRepository paymentRepository;

    @Autowired
    OutboxSpringRepository outboxRepository;

    @BeforeEach
    void pointWebhooksAtGateway() {
        MOCK_PSP.setWebhookBaseUrl("http://localhost:" + serverPort);
    }

    @Test
    void fullLifecycleWithSyncAuthorization() throws Exception {
        String id = createPayment("mock-a", "key-a-1");

        awaitStatus(id, PaymentStatus.AUTHORIZED);
        assertThat(consumeEvent(id, "PaymentAuthorized")).contains("\"type\":\"PaymentAuthorized\"");

        ResponseEntity<Map> capture = post("/api/v1/payments/{id}/capture", "key-a-2", null, id);
        assertThat(capture.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        awaitStatus(id, PaymentStatus.CAPTURED);
        assertThat(consumeEvent(id, "PaymentCaptured")).contains("\"type\":\"PaymentCaptured\"");

        Map<String, Object> fetched = rest.getForEntity("/api/v1/payments/{id}", Map.class, id).getBody();
        assertThat(fetched).isNotNull();
        assertThat(fetched.get("status")).isEqualTo("CAPTURED");
    }

    @Test
    void replaysSameIdempotencyKey() {
        String first = createPayment("mock-a", "key-replay");
        String second = createPayment("mock-a", "key-replay");

        assertThat(second).isEqualTo(first);
    }

    @Test
    void failsOverToHealthyProvider() throws Exception {
        // mock-b is configured to fail, so the request must be routed to mock-a.
        String id = createPayment("mock-b", "key-b-1");

        awaitStatus(id, PaymentStatus.AUTHORIZED);
        Map<String, Object> fetched = rest.getForEntity("/api/v1/payments/{id}", Map.class, id).getBody();
        assertThat(fetched).isNotNull();
        assertThat(fetched.get("pspId")).isEqualTo("mock-a");
    }

    @Test
    void declineMarksPaymentFailed() throws Exception {
        String id = createPayment("mock-c", "key-c-1");

        awaitStatus(id, PaymentStatus.FAILED);
        assertThat(consumeEvent(id, "PaymentFailed")).contains("\"type\":\"PaymentFailed\"");

        Map<String, Object> fetched = rest.getForEntity("/api/v1/payments/{id}", Map.class, id).getBody();
        assertThat(fetched).isNotNull();
        assertThat((String) fetched.get("failureReason")).contains("card_declined");
    }

    @Test
    void asyncWebhookAuthorizesPayment() throws Exception {
        String id = createPayment("mock-d", "key-d-1");

        // The PSP answers 202 and pushes payment.authorized via webhook.
        awaitStatus(id, PaymentStatus.AUTHORIZED);
        assertThat(consumeEvent(id, "PaymentAuthorized")).contains("\"type\":\"PaymentAuthorized\"");
    }

    @Test
    void cancelBeforeAuthorization() throws Exception {
        // mock-t never answers within the timeout, keeping the payment in CREATED state.
        String id = createPayment("mock-t", "key-t-1");

        ResponseEntity<Map> cancel = post("/api/v1/payments/{id}/cancel", "key-t-2", null, id);
        assertThat(cancel.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

        awaitStatus(id, PaymentStatus.CANCELLED);
        assertThat(consumeEvent(id, "PaymentCancelled")).contains("\"type\":\"PaymentCancelled\"");
    }

    private String createPayment(String pspId, String idempotencyKey) {
        Map<String, Object> body = Map.of(
                "merchantId", MERCHANT,
                "amountMinor", 25000,
                "currency", "EUR",
                "preferredPsp", pspId);
        ResponseEntity<Map> response = post("/api/v1/payments", idempotencyKey, body, (Object) null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        return (String) response.getBody().get("id");
    }

    private ResponseEntity<Map> post(String urlTemplate, String idempotencyKey, Object body, Object... uriVars) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Idempotency-Key", idempotencyKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Object> request = new HttpEntity<>(body, headers);
        return rest.exchange(urlTemplate, HttpMethod.POST, request, Map.class, uriVars);
    }

    private void awaitStatus(String id, PaymentStatus expected) throws Exception {
        awaitUntil(() -> paymentRepository.findById(UUID.fromString(id))
                .map(entity -> expected.name().equals(entity.getStatus()))
                .orElse(false));
    }

    private String consumeEvent(String orderId, String eventType) throws Exception {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(TOPIC));
            long deadline = System.currentTimeMillis() + 30_000;
            while (System.currentTimeMillis() < deadline) {
                for (ConsumerRecord<String, String> record : consumer.poll(Duration.ofMillis(500))) {
                    if (orderId.equals(record.key()) && record.value().contains("\"type\":\"" + eventType + "\"")) {
                        return record.value();
                    }
                }
            }
        }
        fail("Event %s for payment %s was not received within timeout".formatted(eventType, orderId));
        return null;
    }

    private static void awaitUntil(BooleanSupplier condition) throws Exception {
        long deadline = System.currentTimeMillis() + 30_000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(200);
        }
        fail("Condition was not met within timeout");
    }
}
