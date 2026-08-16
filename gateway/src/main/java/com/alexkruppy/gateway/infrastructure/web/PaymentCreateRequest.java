package com.alexkruppy.gateway.infrastructure.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentCreateRequest(
        @NotBlank String merchantId,
        @Positive long amountMinor,
        @NotBlank @Size(min = 3, max = 3) String currency,
        String preferredPsp) {
}
