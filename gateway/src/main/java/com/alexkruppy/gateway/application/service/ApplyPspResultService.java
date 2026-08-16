package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.port.in.ApplyPspResultUseCase;
import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentNotFoundException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.alexkruppy.gateway.domain.payment.PspId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

/**
 * Applies PSP results coming from a synchronous response, a webhook or a
 * retried outbox command. Every method is idempotent: re-applying a result the
 * aggregate already reflects is a no-op, which makes at-least-once delivery of
 * webhooks safe.
 */
@Service
public class ApplyPspResultService implements ApplyPspResultUseCase {

    private final PaymentIntentRepository repository;
    private final DomainEventPublisher publisher;
    private final Clock clock;

    public ApplyPspResultService(PaymentIntentRepository repository, DomainEventPublisher publisher, Clock clock) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void authorized(PaymentIntentId id, PspId pspId, String pspPaymentId, String authorizationCode) {
        PaymentIntent intent = load(id);
        if (intent.status() == PaymentStatus.AUTHORIZED) {
            return;
        }
        intent.authorize(pspId, pspPaymentId, authorizationCode, clock);
        repository.save(intent);
        publisher.publish(id, intent.pullEvents());
    }

    @Override
    @Transactional
    public void captured(PaymentIntentId id, String pspPaymentId) {
        PaymentIntent intent = load(id);
        if (intent.status() == PaymentStatus.CAPTURED) {
            return;
        }
        intent.capture(pspPaymentId, clock);
        repository.save(intent);
        publisher.publish(id, intent.pullEvents());
    }

    @Override
    @Transactional
    public void failed(PaymentIntentId id, String reason) {
        PaymentIntent intent = load(id);
        if (intent.status() == PaymentStatus.FAILED) {
            return;
        }
        intent.fail(reason, clock);
        repository.save(intent);
        publisher.publish(id, intent.pullEvents());
    }

    private PaymentIntent load(PaymentIntentId id) {
        return repository.findById(id)
                .orElseThrow(() -> new PaymentIntentNotFoundException(id));
    }
}
