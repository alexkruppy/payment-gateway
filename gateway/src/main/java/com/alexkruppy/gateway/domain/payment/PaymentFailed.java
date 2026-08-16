package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

public record PaymentFailed(PaymentIntentId paymentId, String reason, Money money, Instant occurredAt)
        implements PaymentDomainEvent {
}
