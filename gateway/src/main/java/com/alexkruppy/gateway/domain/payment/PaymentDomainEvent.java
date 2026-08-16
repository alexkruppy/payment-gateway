package com.alexkruppy.gateway.domain.payment;

import java.time.Instant;

/**
 * A domain event emitted by the {@link PaymentIntent} aggregate. Events are
 * recorded during a command and published atomically with the state change
 * via the transactional outbox.
 */
public sealed interface PaymentDomainEvent
        permits PaymentIntentCreated, PaymentAuthorized, PaymentCaptured, PaymentFailed, PaymentCancelled {

    PaymentIntentId paymentId();

    Instant occurredAt();
}
