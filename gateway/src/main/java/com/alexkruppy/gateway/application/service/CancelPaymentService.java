package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.CancelPaymentUseCase;
import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class CancelPaymentService extends IdempotentService implements CancelPaymentUseCase {

    private final PaymentIntentRepository repository;
    private final DomainEventPublisher publisher;
    private final Clock clock;

    public CancelPaymentService(IdempotencyStore idempotencyStore, ObjectMapper objectMapper,
                                PaymentIntentRepository repository, DomainEventPublisher publisher, Clock clock) {
        super(idempotencyStore, objectMapper);
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PaymentView cancel(PaymentIntentId id, IdempotencyKey idempotencyKey) {
        return replayOrExecute(idempotencyKey, new CancelRequest(id), PaymentView.class, () -> doCancel(id));
    }

    private PaymentView doCancel(PaymentIntentId id) {
        PaymentIntent intent = repository.findById(id)
                .orElseThrow(() -> new PaymentIntentNotFoundException(id));
        intent.cancel(clock);
        repository.save(intent);
        publisher.publish(id, intent.pullEvents());
        return PaymentView.from(intent);
    }

    private record CancelRequest(PaymentIntentId id) {
    }
}
