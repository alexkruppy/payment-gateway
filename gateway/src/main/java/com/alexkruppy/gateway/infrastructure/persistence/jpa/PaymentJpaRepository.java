package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class PaymentJpaRepository implements PaymentIntentRepository {

    private final PaymentIntentSpringRepository springRepository;

    public PaymentJpaRepository(PaymentIntentSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public Optional<PaymentIntent> findById(PaymentIntentId id) {
        return springRepository.findById(id.value()).map(PaymentIntentMapper::toDomain);
    }

    @Override
    public void save(PaymentIntent intent) {
        springRepository.save(PaymentIntentMapper.toEntity(intent));
    }
}
