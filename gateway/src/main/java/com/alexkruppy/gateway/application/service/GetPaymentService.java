package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.GetPaymentUseCase;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GetPaymentService implements GetPaymentUseCase {

    private final PaymentIntentRepository repository;

    public GetPaymentService(PaymentIntentRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentView get(PaymentIntentId id) {
        PaymentIntent intent = repository.findById(id)
                .orElseThrow(() -> new PaymentIntentNotFoundException(id));
        return PaymentView.from(intent);
    }
}
