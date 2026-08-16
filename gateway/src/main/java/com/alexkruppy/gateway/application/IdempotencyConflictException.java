package com.alexkruppy.gateway.application;

import com.alexkruppy.gateway.domain.payment.IdempotencyKey;

/**
 * Thrown when an idempotency key is reused with a different request payload.
 * The client must use a fresh key; the previous result is not returned.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(IdempotencyKey key) {
        super("Idempotency key '" + key.value() + "' was already used with a different request");
    }
}
