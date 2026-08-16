package com.alexkruppy.gateway.application.port.out;

import com.alexkruppy.gateway.domain.payment.PaymentDomainEvent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;

import java.util.List;

/**
 * Publishes domain events atomically with the aggregate state change, via the
 * transactional outbox: the event is written in the same transaction as the
 * aggregate and relayed to Kafka afterwards.
 */
public interface DomainEventPublisher {

    void publish(PaymentIntentId aggregateId, List<? extends PaymentDomainEvent> events);
}
