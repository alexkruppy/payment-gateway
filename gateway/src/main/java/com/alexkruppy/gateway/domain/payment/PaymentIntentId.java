package com.alexkruppy.gateway.domain.payment;

import java.util.UUID;

public record PaymentIntentId(UUID value) {

    public PaymentIntentId {
        if (value == null) {
            throw new IllegalArgumentException("PaymentIntentId must not be null");
        }
    }

    public static PaymentIntentId random() {
        return new PaymentIntentId(UUID.randomUUID());
    }

    public static PaymentIntentId fromString(String value) {
        return new PaymentIntentId(UUID.fromString(value));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
