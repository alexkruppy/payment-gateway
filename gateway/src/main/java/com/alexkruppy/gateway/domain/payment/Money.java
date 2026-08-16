package com.alexkruppy.gateway.domain.payment;

import java.util.Currency;
import java.util.Objects;

/**
 * Money in minor units (cents for most currencies) to avoid binary
 * floating point rounding and representational ambiguity of BigDecimal scale.
 *
 * @param minorUnits amount in the smallest currency unit
 * @param currency   ISO-4217 currency
 */
public record Money(long minorUnits, Currency currency) {

    public Money {
        Objects.requireNonNull(currency, "currency");
        if (minorUnits < 0) {
            throw new IllegalArgumentException("amount must not be negative: " + minorUnits);
        }
    }

    public static Money of(long minorUnits, String currencyCode) {
        return new Money(minorUnits, Currency.getInstance(currencyCode));
    }

    public Money add(Money other) {
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                    "currency mismatch: " + currency + " vs " + other.currency);
        }
        return new Money(minorUnits + other.minorUnits, currency);
    }
}
