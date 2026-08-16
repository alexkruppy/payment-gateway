package com.alexkruppy.gateway.infrastructure.events;

import com.alexkruppy.gateway.domain.payment.PaymentIntentId;

import java.time.Instant;
import java.util.UUID;

/**
 * Kafka message wrapper; the consumer should deduplicate by {@code eventId}.
 */
public record EventEnvelope(UUID eventId, PaymentIntentId aggregateId, String type, Instant occurredAt,
                            String payload) {
}
