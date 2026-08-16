package com.alexkruppy.gateway.application.port.in;

import com.alexkruppy.gateway.application.model.CreatePaymentCommand;
import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;

public interface CreatePaymentUseCase {

    /**
     * Creates a payment intent and reliably schedules the authorization at the
     * selected PSP. Repeating the call with the same idempotency key returns
     * the original result instead of creating a duplicate.
     */
    PaymentView create(CreatePaymentCommand command, IdempotencyKey idempotencyKey);
}
