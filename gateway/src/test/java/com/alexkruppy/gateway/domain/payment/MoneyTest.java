package com.alexkruppy.gateway.domain.payment;

import org.junit.jupiter.api.Test;

import java.util.Currency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void storesAmountInMinorUnits() {
        Money money = Money.of(25000, "EUR");

        assertThat(money.minorUnits()).isEqualTo(25000);
        assertThat(money.currency()).isEqualTo(Currency.getInstance("EUR"));
    }

    @Test
    void addsSameCurrency() {
        Money total = Money.of(10000, "USD").add(Money.of(2500, "USD"));

        assertThat(total.minorUnits()).isEqualTo(12500);
    }

    @Test
    void rejectsCurrencyMismatchOnAdd() {
        assertThatThrownBy(() -> Money.of(100, "USD").add(Money.of(100, "EUR")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("currency mismatch");
    }

    @Test
    void rejectsUnknownCurrency() {
        assertThatThrownBy(() -> Money.of(100, "NOTACUR"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeAmount() {
        assertThatThrownBy(() -> Money.of(-5, "EUR"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be negative");
    }
}
