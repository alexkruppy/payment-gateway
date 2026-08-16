package com.alexkruppy.gateway.application.port.in;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;

public interface CancelPaymentUseCase {

    PaymentView cancel(PaymentIntentId id, IdempotencyKey idempotencyKey);
}
