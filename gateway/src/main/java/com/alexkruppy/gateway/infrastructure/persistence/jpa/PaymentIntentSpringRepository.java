package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentIntentSpringRepository extends JpaRepository<PaymentIntentJpaEntity, UUID> {
}
