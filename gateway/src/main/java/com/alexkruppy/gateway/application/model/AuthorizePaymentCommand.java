package com.alexkruppy.gateway.application.model;

import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Payload of an "authorize at PSP" command persisted in the outbox.
 */
public record AuthorizePaymentCommand(PaymentIntentId paymentId, Money money, PspId preferredPsp) {
}
