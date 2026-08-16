package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.CapturePaymentUseCase;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.application.port.out.PspCommandScheduler;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.IllegalPaymentStateException;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CapturePaymentService extends IdempotentService implements CapturePaymentUseCase {

    private final PaymentIntentRepository repository;
    private final PspCommandScheduler commandScheduler;

    public CapturePaymentService(IdempotencyStore idempotencyStore, ObjectMapper objectMapper,
                                 PaymentIntentRepository repository, PspCommandScheduler commandScheduler) {
        super(idempotencyStore, objectMapper);
        this.repository = repository;
        this.commandScheduler = commandScheduler;
    }

    @Override
    @Transactional
    public PaymentView capture(PaymentIntentId id, IdempotencyKey idempotencyKey) {
        return replayOrExecute(idempotencyKey, new CaptureRequest(id), PaymentView.class, () -> doCapture(id));
    }

    private PaymentView doCapture(PaymentIntentId id) {
        PaymentIntent intent = repository.findById(id)
                .orElseThrow(() -> new PaymentIntentNotFoundException(id));
        if (intent.status() != PaymentStatus.AUTHORIZED) {
            throw new IllegalPaymentStateException(
                    "Payment " + id + " is " + intent.status() + ": only an AUTHORIZED payment can be captured");
        }
        commandScheduler.scheduleCapture(id, intent.money(), intent.pspId());
        return PaymentView.from(intent);
    }

    private record CaptureRequest(PaymentIntentId id) {
    }
}
