package com.alexkruppy.gateway.infrastructure.events;

import com.alexkruppy.gateway.application.model.AuthorizePaymentCommand;
import com.alexkruppy.gateway.application.model.CapturePaymentCommand;
import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.application.port.out.PspCommandScheduler;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentDomainEvent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.OutboxEventJpaEntity;
import com.alexkruppy.gateway.infrastructure.persistence.jpa.OutboxSpringRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Writes outbox rows inside the caller's transaction. Nothing is ever deleted
 * or published here directly — the relay picks rows up later, which makes the
 * aggregate state, its events and its pending PSP commands consistent.
 */
@Component
public class OutboxWriter implements DomainEventPublisher, PspCommandScheduler {

    public static final String TYPE_DOMAIN_EVENT = "DOMAIN_EVENT";
    public static final String TYPE_PSP_COMMAND = "PSP_COMMAND";
    public static final String EVENT_AUTHORIZE = "AUTHORIZE";
    public static final String EVENT_CAPTURE = "CAPTURE";

    private final OutboxSpringRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxWriter(OutboxSpringRepository outboxRepository, ObjectMapper objectMapper, Clock clock) {
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(PaymentIntentId aggregateId, List<? extends PaymentDomainEvent> events) {
        for (PaymentDomainEvent event : events) {
            EventEnvelope envelope = new EventEnvelope(
                    UUID.randomUUID(),
                    aggregateId,
                    event.getClass().getSimpleName(),
                    event.occurredAt(),
                    toJson(event));
            append(aggregateId, TYPE_DOMAIN_EVENT, event.getClass().getSimpleName(), toJson(envelope));
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void scheduleAuthorize(PaymentIntentId id, Money money, PspId preferredPsp) {
        append(id, TYPE_PSP_COMMAND, EVENT_AUTHORIZE, toJson(new AuthorizePaymentCommand(id, money, preferredPsp)));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void scheduleCapture(PaymentIntentId id, Money money, PspId preferredPsp) {
        append(id, TYPE_PSP_COMMAND, EVENT_CAPTURE, toJson(new CapturePaymentCommand(id, money, preferredPsp)));
    }

    private void append(PaymentIntentId aggregateId, String outboxType, String eventType, String payload) {
        OutboxEventJpaEntity entity = new OutboxEventJpaEntity();
        entity.setId(UUID.randomUUID());
        entity.setAggregateId(aggregateId.value());
        entity.setOutboxType(outboxType);
        entity.setEventType(eventType);
        entity.setPayload(payload);
        entity.setCreatedAt(clock.instant());
        outboxRepository.save(entity);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize outbox payload", e);
        }
    }
}
