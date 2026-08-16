package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

public record PaymentCaptured(PaymentIntentId paymentId, String pspPaymentId, Money money, Instant occurredAt)
        implements PaymentDomainEvent {
}
