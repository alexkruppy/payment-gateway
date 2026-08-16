package com.alexkruppy.mockpsp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * A simulated Payment Service Provider.
 *
 * <p>Supports the behaviours a real PSP can have in a sandbox: synchronous
 * approval/decline, async results pushed as webhooks, outages and timeouts.
 * Approvals are keyed by the gateway payment id, so repeated authorize calls
 * for the same payment are idempotent (matching real PSP semantics).</p>
 */
public final class MockPspServer {

    public enum Behavior {
        SYNC_APPROVE,
        SYNC_DECLINE,
        ASYNC_WEBHOOK,
        FAIL,
        TIMEOUT
    }

    private static final String PSP_ID = "mock";
    private static final String SIGNATURE_HEADER = "X-Signature";

    private final String host;
    private final int port;
    private volatile String webhookBaseUrl;
    private final String webhookSecret;
    private final Behavior defaultBehavior;
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, PaymentState> payments = new ConcurrentHashMap<>();
    private HttpServer server;

    private MockPspServer(Builder builder) {
        this.host = builder.host;
        this.port = builder.port;
        this.webhookBaseUrl = builder.webhookBaseUrl;
        this.webhookSecret = builder.webhookSecret;
        this.defaultBehavior = builder.defaultBehavior;
    }

    public static Builder builder() {
        return new Builder();
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/v1/authorize", this::handleAuthorize);
        server.createContext("/v1/capture", this::handleCapture);
        server.createContext("/health", this::handleHealth);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    public int port() {
        return server.getAddress().getPort();
    }

    /**
     * The gateway URL the mock PSP pushes webhooks to. Made mutable so tests
     * can point it at the randomly assigned test server port.
     */
    public void setWebhookBaseUrl(String webhookBaseUrl) {
        this.webhookBaseUrl = webhookBaseUrl;
    }

    private void handleHealth(HttpExchange exchange) throws IOException {
        respond(exchange, 200, mapper.createObjectNode().put("status", "ok"));
    }

    private void handleAuthorize(HttpExchange exchange) throws IOException {
        JsonNode body = mapper.readTree(exchange.getRequestBody());
        String paymentId = body.path("paymentId").asText();
        long amountMinor = body.path("amountMinor").asLong();
        String currency = body.path("currency").asText();
        Behavior behavior = behavior(exchange);

        switch (behavior) {
            case TIMEOUT -> sleep(15_000);
            case FAIL -> {
                respond(exchange, 503, error("psp_unavailable"));
                return;
            }
            default -> {
            }
        }

        PaymentState existing = payments.get(paymentId);
        if (existing != null) {
            respond(exchange, 200, authorizeResponse(existing, amountMinor, currency));
            return;
        }

        switch (behavior) {
            case ASYNC_WEBHOOK -> {
                PaymentState pending = PaymentState.pending();
                payments.put(paymentId, pending);
                respond(exchange, 202, authorizeResponse(pending, amountMinor, currency));
                pushWebhook("payment.authorized", paymentId, pending, amountMinor, currency);
            }
            case SYNC_DECLINE -> {
                PaymentState declined = PaymentState.declined("card_declined");
                payments.put(paymentId, declined);
                respond(exchange, 200, authorizeResponse(declined, amountMinor, currency));
            }
            default -> {
                PaymentState approved = PaymentState.approved();
                payments.put(paymentId, approved);
                respond(exchange, 200, authorizeResponse(approved, amountMinor, currency));
            }
        }
    }

    private void handleCapture(HttpExchange exchange) throws IOException {
        JsonNode body = mapper.readTree(exchange.getRequestBody());
        String paymentId = body.path("paymentId").asText();
        long amountMinor = body.path("amountMinor").asLong();
        String currency = body.path("currency").asText();
        Behavior behavior = behavior(exchange);

        switch (behavior) {
            case TIMEOUT -> sleep(15_000);
            case FAIL -> {
                respond(exchange, 503, error("psp_unavailable"));
                return;
            }
            default -> {
            }
        }

        PaymentState current = payments.get(paymentId);
        if (current == null || !"AUTHORIZED".equals(current.status)) {
            respond(exchange, 409, error("not_authorized"));
            return;
        }

        switch (behavior) {
            case ASYNC_WEBHOOK -> {
                current.status = "PENDING_CAPTURE";
                respond(exchange, 202, captureResponse(current));
                pushWebhook("payment.captured", paymentId, current, amountMinor, currency);
            }
            case SYNC_DECLINE -> {
                current.status = "CAPTURE_DECLINED";
                current.declineReason = "capture_declined";
                respond(exchange, 200, captureResponse(current));
            }
            default -> {
                current.status = "CAPTURED";
                respond(exchange, 200, captureResponse(current));
            }
        }
    }

    private Behavior behavior(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("X-Mock-Behavior");
        if (header != null && !header.isBlank()) {
            try {
                return Behavior.valueOf(header.trim());
            } catch (IllegalArgumentException ignored) {
                // fall through to default
            }
        }
        return defaultBehavior;
    }

    private ObjectNode authorizeResponse(PaymentState state, long amountMinor, String currency) {
        ObjectNode node = mapper.createObjectNode();
        node.put("pspPaymentId", state.pspPaymentId);
        node.put("status", state.status);
        node.put("amountMinor", amountMinor);
        node.put("currency", currency);
        if (state.authorizationCode != null) {
            node.put("authorizationCode", state.authorizationCode);
        }
        if (state.declineReason != null) {
            node.put("declineReason", state.declineReason);
        }
        return node;
    }

    private ObjectNode captureResponse(PaymentState state) {
        ObjectNode node = mapper.createObjectNode();
        node.put("pspPaymentId", state.pspPaymentId);
        node.put("status", state.status);
        if (state.declineReason != null) {
            node.put("declineReason", state.declineReason);
        }
        return node;
    }

    private ObjectNode error(String code) {
        ObjectNode node = mapper.createObjectNode();
        node.put("error", code);
        return node;
    }

    private void pushWebhook(String type, String paymentId, PaymentState state, long amountMinor, String currency) {
        ObjectNode node = mapper.createObjectNode();
        node.put("type", type);
        node.put("paymentId", paymentId);
        node.put("pspPaymentId", state.pspPaymentId);
        node.put("status", state.status);
        node.put("amountMinor", amountMinor);
        node.put("currency", currency);
        if (state.authorizationCode != null) {
            node.put("authorizationCode", state.authorizationCode);
        }
        if (state.declineReason != null) {
            node.put("declineReason", state.declineReason);
        }
        byte[] body;
        try {
            body = mapper.writeValueAsBytes(node);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        String signature = hmac(webhookSecret, body);
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(webhookBaseUrl + "/webhooks/psp/" + PSP_ID))
                .header("Content-Type", "application/json")
                .header(SIGNATURE_HEADER, signature)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        try {
            client.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String hmac(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void respond(HttpExchange exchange, int status, JsonNode body) throws IOException {
        byte[] bytes = mapper.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class PaymentState {
        String pspPaymentId;
        String status;
        String authorizationCode;
        String declineReason;

        PaymentState(String pspPaymentId, String status) {
            this.pspPaymentId = pspPaymentId;
            this.status = status;
        }

        static PaymentState approved() {
            PaymentState state = new PaymentState(UUID.randomUUID().toString(), "AUTHORIZED");
            state.authorizationCode = "auth-" + state.pspPaymentId.substring(0, 8);
            return state;
        }

        static PaymentState declined(String reason) {
            PaymentState state = new PaymentState(UUID.randomUUID().toString(), "DECLINED");
            state.declineReason = reason;
            return state;
        }

        static PaymentState pending() {
            return new PaymentState(UUID.randomUUID().toString(), "PENDING");
        }
    }

    public static final class Builder {
        private String host = "localhost";
        private int port = 8081;
        private String webhookBaseUrl = "http://localhost:8080";
        private String webhookSecret = "mock-secret";
        private Behavior defaultBehavior = Behavior.SYNC_APPROVE;

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder webhookBaseUrl(String webhookBaseUrl) {
            this.webhookBaseUrl = webhookBaseUrl;
            return this;
        }

        public Builder webhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
            return this;
        }

        public Builder defaultBehavior(Behavior defaultBehavior) {
            this.defaultBehavior = defaultBehavior;
            return this;
        }

        public MockPspServer build() {
            return new MockPspServer(this);
        }
    }
}
