package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

public record PaymentAuthorized(PaymentIntentId paymentId, PspId pspId, String pspPaymentId,
                                String authorizationCode, Money money, Instant occurredAt)
        implements PaymentDomainEvent {
}
