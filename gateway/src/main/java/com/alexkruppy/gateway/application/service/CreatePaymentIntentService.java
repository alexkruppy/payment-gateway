package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.model.CreatePaymentCommand;
import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.in.CreatePaymentUseCase;
import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.application.port.out.PspCommandScheduler;
import com.alexkruppy.gateway.application.port.out.PspSelectionPolicy;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.alexkruppy.gateway.domain.payment.PspId;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Service
public class CreatePaymentIntentService extends IdempotentService implements CreatePaymentUseCase {

    private final PaymentIntentRepository repository;
    private final DomainEventPublisher publisher;
    private final PspCommandScheduler commandScheduler;
    private final PspSelectionPolicy selectionPolicy;
    private final Clock clock;

    public CreatePaymentIntentService(IdempotencyStore idempotencyStore, ObjectMapper objectMapper,
                                      PaymentIntentRepository repository, DomainEventPublisher publisher,
                                      PspCommandScheduler commandScheduler, PspSelectionPolicy selectionPolicy,
                                      Clock clock) {
        super(idempotencyStore, objectMapper);
        this.repository = repository;
        this.publisher = publisher;
        this.commandScheduler = commandScheduler;
        this.selectionPolicy = selectionPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PaymentView create(CreatePaymentCommand command, IdempotencyKey idempotencyKey) {
        return replayOrExecute(idempotencyKey, command, PaymentView.class, () -> doCreate(command, idempotencyKey));
    }

    private PaymentView doCreate(CreatePaymentCommand command, IdempotencyKey idempotencyKey) {
        PaymentIntentId id = PaymentIntentId.random();
        PspId pspId = selectionPolicy.select(command.merchantId(), command.preferredPsp());
        PaymentIntent intent = PaymentIntent.create(id, command.merchantId(), command.money(), idempotencyKey, pspId, clock);
        repository.save(intent);
        publisher.publish(id, intent.pullEvents());
        // The authorize command goes through the same outbox so it is not lost
        // if the process dies right after the aggregate was persisted.
        commandScheduler.scheduleAuthorize(id, command.money(), pspId);
        return PaymentView.from(intent);
    }
}
