package com.alexkruppy.gateway.application.model;

import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Read model returned by the API and cached in idempotency records so a replay
 * returns exactly what the original request returned.
 */
public record PaymentView(UUID id, String merchantId, long amountMinor, String currency, PaymentStatus status,
                          String pspId, String pspPaymentId, String authorizationCode, String failureReason,
                          Instant createdAt) {

    public static PaymentView from(PaymentIntent intent) {
        return new PaymentView(
                intent.id().value(),
                intent.merchantId().value(),
                intent.money().minorUnits(),
                intent.money().currency().getCurrencyCode(),
                intent.status(),
                intent.pspId() == null ? null : intent.pspId().value(),
                intent.pspPaymentId(),
                intent.authorizationCode(),
                intent.failureReason(),
                intent.createdAt());
    }
}
