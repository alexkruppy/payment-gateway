package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

public record PaymentIntentCreated(PaymentIntentId paymentId, MerchantId merchantId, Money money,
                                   IdempotencyKey idempotencyKey, PspId pspId, Instant occurredAt)
        implements PaymentDomainEvent {
}
