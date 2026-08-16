package com.alexkruppy.gateway.domain.payment;

import java.util.Objects;

public record PspId(String value) {

    public PspId {
        Objects.requireNonNull(value, "PspId must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("PspId must not be blank");
        }
    }
}
