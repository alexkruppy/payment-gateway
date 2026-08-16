package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FailoverPspAdapterTest {

    private static final PaymentIntentId PAYMENT = PaymentIntentId.random();
    private static final Money MONEY = Money.of(1000, "EUR");

    @Test
    void failsOverWhenPreferredProviderIsUnavailable() {
        PspAdapter first = unavailable(new PspId("mock-a"));
        PspAdapter second = approved(new PspId("mock-b"));
        FailoverPspAdapter failover = new FailoverPspAdapter(List.of(first, second));

        PspAdapter.PspAuthorizeResult result = failover.authorize(authorizeRequest(new PspId("mock-a")));

        assertThat(result).isInstanceOf(PspAdapter.PspAuthorizeResult.Approved.class);
        assertThat(result).extracting("pspId").isEqualTo(new PspId("mock-b"));
    }

    @Test
    void doesNotFailOverOnDecline() {
        PspAdapter first = declined(new PspId("mock-a"));
        PspAdapter second = approved(new PspId("mock-b"));
        FailoverPspAdapter failover = new FailoverPspAdapter(List.of(first, second));

        PspAdapter.PspAuthorizeResult result = failover.authorize(authorizeRequest(new PspId("mock-a")));

        assertThat(result).isInstanceOf(PspAdapter.PspAuthorizeResult.Declined.class);
        verify(second, never()).authorize(any());
    }

    @Test
    void throwsWhenAllProvidersUnavailable() {
        FailoverPspAdapter failover = new FailoverPspAdapter(List.of(
                unavailable(new PspId("mock-a")), unavailable(new PspId("mock-b"))));

        assertThatThrownBy(() -> failover.authorize(authorizeRequest(new PspId("mock-a"))))
                .isInstanceOf(PspUnavailableException.class)
                .hasMessageContaining("All PSPs unavailable");
    }

    @Test
    void prefersRequestedProvider() {
        PspAdapter first = approved(new PspId("mock-a"));
        PspAdapter second = approved(new PspId("mock-b"));
        FailoverPspAdapter failover = new FailoverPspAdapter(List.of(first, second));

        failover.authorize(authorizeRequest(new PspId("mock-b")));

        verify(second).authorize(any());
        verify(first, never()).authorize(any());
    }

    private static PspAdapter.PspAuthorizeRequest authorizeRequest(PspId preferred) {
        return new PspAdapter.PspAuthorizeRequest(PAYMENT, MONEY, preferred);
    }

    private static PspAdapter unavailable(PspId id) {
        PspAdapter adapter = mock(PspAdapter.class);
        when(adapter.id()).thenReturn(id);
        when(adapter.authorize(any())).thenThrow(new PspUnavailableException("boom"));
        return adapter;
    }

    private static PspAdapter approved(PspId id) {
        PspAdapter adapter = mock(PspAdapter.class);
        when(adapter.id()).thenReturn(id);
        when(adapter.authorize(any())).thenReturn(
                new PspAdapter.PspAuthorizeResult.Approved(PAYMENT, id, "psp-x", "auth-x"));
        return adapter;
    }

    private static PspAdapter declined(PspId id) {
        PspAdapter adapter = mock(PspAdapter.class);
        when(adapter.id()).thenReturn(id);
        when(adapter.authorize(any())).thenReturn(
                new PspAdapter.PspAuthorizeResult.Declined(PAYMENT, "card_declined"));
        return adapter;
    }
}
