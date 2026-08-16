package com.alexkruppy.gateway.application.model;

import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Payload of a "capture at PSP" command persisted in the outbox.
 */
public record CapturePaymentCommand(PaymentIntentId paymentId, Money money, PspId preferredPsp) {
}
