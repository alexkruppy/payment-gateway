package com.alexkruppy.gateway.infrastructure.persistence.jpa;

import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * PostgreSQL-specific implementation: {@link #tryReserve} performs an atomic
 * {@code INSERT ... ON CONFLICT DO NOTHING RETURNING}, which both serialises
 * concurrent requests on the same key and tells the caller who "won".
 */
@Repository
public class IdempotencyStoreImpl implements IdempotencyStore {

    private final IdempotencySpringRepository repository;
    private final JdbcTemplate jdbcTemplate;

    public IdempotencyStoreImpl(IdempotencySpringRepository repository, JdbcTemplate jdbcTemplate) {
        this.repository = repository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean tryReserve(IdempotencyKey key, String requestHash) {
        List<String> inserted = jdbcTemplate.queryForList(
                "insert into idempotency_record (idempotency_key, request_hash, response_json, created_at) "
                        + "values (?, ?, null, now()) "
                        + "on conflict (idempotency_key) do nothing "
                        + "returning idempotency_key",
                String.class, key.value(), requestHash);
        return !inserted.isEmpty();
    }

    @Override
    public Optional<IdempotencyEntry> findByKey(IdempotencyKey key) {
        return repository.findByIdempotencyKey(key.value())
                .map(entity -> new IdempotencyEntry(entity.getRequestHash(), entity.getResponseJson()));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void complete(IdempotencyKey key, String responseJson) {
        repository.complete(key.value(), responseJson);
    }
}
