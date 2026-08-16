package com.alexkruppy.gateway.application.port.out;

import com.alexkruppy.gateway.domain.payment.IdempotencyKey;

import java.util.Optional;

/**
 * Persists idempotency records so that repeating a mutating request returns
 * the original response instead of being executed twice.
 *
 * <p>{@link #tryReserve} atomically claims the key (PostgreSQL
 * {@code INSERT ... ON CONFLICT DO NOTHING RETURNING}); a concurrent request
 * with the same key blocks on the unique index until the first transaction
 * commits, then observes the stored result.</p>
 */
public interface IdempotencyStore {

    /**
     * @return true if this call claimed the key and may proceed; false if the
     * key already exists (the caller should replay or detect a conflict)
     */
    boolean tryReserve(IdempotencyKey key, String requestHash);

    Optional<IdempotencyEntry> findByKey(IdempotencyKey key);

    void complete(IdempotencyKey key, String responseJson);

    record IdempotencyEntry(String requestHash, String responseJson) {
    }
}
