package com.alexkruppy.gateway.domain.payment;

/**
 * Thrown when a command cannot be applied because the aggregate is not in the
 * required state (e.g. capturing a payment that was never authorized).
 */
public class IllegalPaymentStateException extends RuntimeException {

    public IllegalPaymentStateException(String message) {
        super(message);
    }
}
