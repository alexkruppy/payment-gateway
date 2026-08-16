package com.alexkruppy.gateway.domain.payment;

import java.util.Optional;

/**
 * Persistence port for the {@link PaymentIntent} aggregate, kept in the domain
 * so the aggregate never depends on a persistence technology.
 */
public interface PaymentIntentRepository {

    Optional<PaymentIntent> findById(PaymentIntentId id);

    void save(PaymentIntent intent);
}
