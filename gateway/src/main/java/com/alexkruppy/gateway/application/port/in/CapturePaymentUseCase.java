package com.alexkruppy.gateway.application.port.in;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;

public interface CapturePaymentUseCase {

    PaymentView capture(PaymentIntentId id, IdempotencyKey idempotencyKey);
}
