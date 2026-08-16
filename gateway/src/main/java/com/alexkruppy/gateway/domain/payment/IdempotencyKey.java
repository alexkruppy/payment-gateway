package com.alexkruppy.gateway.domain.payment;

import java.util.Objects;

/**
 * Client-supplied key used to make mutating requests idempotent: repeating
 * the same request with the same key returns the original response instead of
 * creating a second payment.
 */
public record IdempotencyKey(String value) {

    private static final int MAX_LENGTH = 64;

    public IdempotencyKey {
        Objects.requireNonNull(value, "IdempotencyKey must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("IdempotencyKey must not be blank");
        }
        if (value.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("IdempotencyKey must not exceed " + MAX_LENGTH + " chars");
        }
    }
}
