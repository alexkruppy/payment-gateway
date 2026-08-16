package com.alexkruppy.gateway.domain.payment;

import java.util.Objects;

public record MerchantId(String value) {

    public MerchantId {
        Objects.requireNonNull(value, "MerchantId must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("MerchantId must not be blank");
        }
    }
}
