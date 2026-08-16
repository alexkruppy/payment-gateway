package com.alexkruppy.gateway.application.port.in;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;

public interface GetPaymentUseCase {

    PaymentView get(PaymentIntentId id);
}
