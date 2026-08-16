package com.alexkruppy.gateway.infrastructure.events;

import com.alexkruppy.gateway.application.model.AuthorizePaymentCommand;
import com.alexkruppy.gateway.application.model.CapturePaymentCommand;
import com.alexkruppy.gateway.application.port.in.ApplyPspResultUseCase;
import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.infrastructure.config.GatewayProperties;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.OutboxEventJpaEntity;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.OutboxSpringRepository;
import com.alexkruppy.gateway.infrastructure.psp.FailoverPspAdapter;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import static com.alexkruppy.gateway.infrastructure.events.OutboxWriter.EVENT_AUTHORIZE;
import static com.alexkruppy.gateway.infrastructure.events.OutboxWriter.EVENT_CAPTURE;
import static com.alexkruppy.gateway.infrastructure.events.OutboxWriter.TYPE_DOMAIN_EVENT;
import static com.alexkruppy.gateway.infrastructure.events.OutboxWriter.TYPE_PSP_COMMAND;

/**
 * Single-threaded polling dispatcher. For each unpublished row, oldest first:
 * <ul>
 *   <li>domain events are published to Kafka (at-least-once, consumers
 *       deduplicate by eventId);</li>
 *   <li>PSP commands are executed against the PSP with failover; transient
 *       failures are retried with a bounded backoff, permanent failures mark
 *       the payment as FAILED.</li>
 * </ul>
 * Processing rows in creation order guarantees that a payment's capture
 * command is only executed after its authorize command completed.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxSpringRepository outboxRepository;
    private final FailoverPspAdapter failoverPsp;
    private final ApplyPspResultUseCase applyPspResult;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final GatewayProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxRelay(OutboxSpringRepository outboxRepository, FailoverPspAdapter failoverPsp,
                       ApplyPspResultUseCase applyPspResult, KafkaTemplate<String, String> kafkaTemplate,
                       GatewayProperties properties, ObjectMapper objectMapper, Clock clock) {
        this.outboxRepository = outboxRepository;
        this.failoverPsp = failoverPsp;
        this.applyPspResult = applyPspResult;
        this.kafkaTemplate = kafkaTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${gateway.outbox.poll-interval}")
    public void relay() {
        List<OutboxEventJpaEntity> batch = outboxRepository.findUnpublished(properties.outbox().batchSize());
        log.info("Outbox relay poll: {} unpublished row(s): {}",
                batch.size(), batch.stream().map(row -> row.getOutboxType() + "/" + row.getEventType() + "/" + row.getId()).toList());
        for (OutboxEventJpaEntity row : batch) {
            try {
                dispatch(row);
            } catch (Exception e) {
                log.error("Outbox relay failed for row {} ({}), will retry on next poll",
                        row.getId(), row.getEventType(), e);
            }
        }
    }

    private void dispatch(OutboxEventJpaEntity row) {
        if (TYPE_DOMAIN_EVENT.equals(row.getOutboxType())) {
            publishToKafka(row);
            markPublished(row);
        } else if (TYPE_PSP_COMMAND.equals(row.getOutboxType())) {
            dispatchPspCommand(row);
        } else {
            log.error("Unknown outbox type {} on row {}, marking published to avoid blocking", row.getOutboxType(),
                    row.getId());
            markPublished(row);
        }
    }

    private void dispatchPspCommand(OutboxEventJpaEntity row) {
        if (isBackoffActive(row)) {
            return;
        }
        try {
            switch (row.getEventType()) {
                case EVENT_AUTHORIZE -> executeAuthorize(row);
                case EVENT_CAPTURE -> executeCapture(row);
                default -> {
                    log.error("Unknown PSP command {} on row {}, marking published", row.getEventType(), row.getId());
                    markPublished(row);
                }
            }
        } catch (PspUnavailableException e) {
            handleTransientFailure(row, e);
        }
    }

    private void executeAuthorize(OutboxEventJpaEntity row) {
        AuthorizePaymentCommand command = read(row.getPayload(), AuthorizePaymentCommand.class);
        PspAdapter.PspAuthorizeResult result = failoverPsp.authorize(
                new PspAdapter.PspAuthorizeRequest(command.paymentId(), command.money(), command.preferredPsp()));
        switch (result) {
            case PspAdapter.PspAuthorizeResult.Approved approved -> {
                applyPspResult.authorized(approved.paymentId(), approved.pspId(), approved.pspPaymentId(),
                        approved.authorizationCode());
                markPublished(row);
            }
            case PspAdapter.PspAuthorizeResult.Declined declined -> {
                applyPspResult.failed(declined.paymentId(), "psp_declined: " + declined.declineReason());
                markPublished(row);
            }
            case PspAdapter.PspAuthorizeResult.Pending ignored ->
                    // The PSP accepted the request and will notify the result as a webhook.
                    markPublished(row);
        }
    }

    private void executeCapture(OutboxEventJpaEntity row) {
        CapturePaymentCommand command = read(row.getPayload(), CapturePaymentCommand.class);
        PspAdapter.PspCaptureResult result = failoverPsp.capture(
                new PspAdapter.PspCaptureRequest(command.paymentId(), command.money(), command.preferredPsp()));
        switch (result) {
            case PspAdapter.PspCaptureResult.Approved approved -> {
                applyPspResult.captured(approved.paymentId(), approved.pspPaymentId());
                markPublished(row);
            }
            case PspAdapter.PspCaptureResult.Declined declined -> {
                applyPspResult.failed(declined.paymentId(), "psp_declined: " + declined.declineReason());
                markPublished(row);
            }
            case PspAdapter.PspCaptureResult.Pending ignored ->
                    markPublished(row);
        }
    }

    private void handleTransientFailure(OutboxEventJpaEntity row, PspUnavailableException e) {
        int attempts = row.getAttempts() + 1;
        row.setAttempts(attempts);
        if (attempts >= properties.outbox().maxAttempts()) {
            log.error("Giving up on PSP command {} for payment {} after {} attempts: {}",
                    row.getEventType(), row.getAggregateId(), attempts, e.getMessage());
            try {
                applyPspResult.failed(new PaymentIntentId(row.getAggregateId()), "psp_unavailable");
            } catch (RuntimeException alreadyTerminal) {
                // e.g. the payment was cancelled while the PSP was unreachable
                log.warn("Could not mark payment {} as failed: {}", row.getAggregateId(),
                        alreadyTerminal.getMessage());
            }
            markPublished(row);
            return;
        }
        log.warn("PSP command {} for payment {} failed (attempt {} of {}): {}; will retry",
                row.getEventType(), row.getAggregateId(), attempts, properties.outbox().maxAttempts(), e.getMessage());
        outboxRepository.save(row);
    }

    private boolean isBackoffActive(OutboxEventJpaEntity row) {
        if (row.getAttempts() == 0) {
            return false;
        }
        Instant nextAllowed = row.getCreatedAt()
                .plus(properties.outbox().backoff().multipliedBy(row.getAttempts()));
        return nextAllowed.isAfter(clock.instant());
    }

    private void publishToKafka(OutboxEventJpaEntity row) {
        String topic = properties.topic();
        String key = row.getAggregateId().toString();
        String payload = row.getPayload();
        log.info("Publishing outbox row {} event={} to Kafka topic='{}' key={} payload={}",
                row.getId(), row.getEventType(), topic, key, payload);
        var result = kafkaTemplate.send(topic, key, payload).join();
        log.info("Published outbox row {} to Kafka topic='{}' partition={} offset={}",
                row.getId(), result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                result.getRecordMetadata().offset());
    }

    private void markPublished(OutboxEventJpaEntity row) {
        row.setPublishedAt(clock.instant());
        outboxRepository.save(row);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not read outbox payload", e);
        }
    }
}
