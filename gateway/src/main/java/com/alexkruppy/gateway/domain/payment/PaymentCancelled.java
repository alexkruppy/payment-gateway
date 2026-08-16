package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

public record PaymentCancelled(PaymentIntentId paymentId, Money money, Instant occurredAt)
        implements PaymentDomainEvent {
}
