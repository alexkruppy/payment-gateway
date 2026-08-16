package com.alexkruppy.gateway.application.port.in;

import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Applies an asynchronous PSP result — from a sync response, a webhook, or a
 * retried command. Safe to call repeatedly: applying a result the aggregate
 * already reflects is a no-op.
 */
public interface ApplyPspResultUseCase {

    void authorized(PaymentIntentId id, PspId pspId, String pspPaymentId, String authorizationCode);

    void captured(PaymentIntentId id, String pspPaymentId);

    void failed(PaymentIntentId id, String reason);
}
