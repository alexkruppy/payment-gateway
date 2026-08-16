package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentAuthorized;
import com.alexkruppy.gateway.domain.payment.PaymentDomainEvent;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.alexkruppy.gateway.domain.payment.PspId;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplyPspResultServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-16T10:00:00Z"), ZoneOffset.UTC);
    private static final PspId PSP = new PspId("mock-a");

    private final PaymentIntentRepository repository = mock(PaymentIntentRepository.class);
    private final DomainEventPublisher publisher = mock(DomainEventPublisher.class);
    private final ApplyPspResultService service = new ApplyPspResultService(repository, publisher, CLOCK);

    @Test
    void authorizeAppliesToCreatedPayment() {
        PaymentIntent intent = created();
        when(repository.findById(intent.id())).thenReturn(Optional.of(intent));

        service.authorized(intent.id(), PSP, "psp-1", "auth-1");

        ArgumentCaptor<PaymentIntent> captor = ArgumentCaptor.forClass(PaymentIntent.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(PaymentStatus.AUTHORIZED);

        ArgumentCaptor<List<PaymentDomainEvent>> events =
                ArgumentCaptor.forClass(List.class);
        verify(publisher).publish(org.mockito.ArgumentMatchers.eq(intent.id()), events.capture());
        assertThat(events.getValue()).singleElement().isInstanceOf(PaymentAuthorized.class);
    }

    @Test
    void authorizeIsIdempotent() {
        PaymentIntent intent = created();
        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);
        when(repository.findById(intent.id())).thenReturn(Optional.of(intent));

        service.authorized(intent.id(), PSP, "psp-1", "auth-1");

        verify(repository, never()).save(any());
    }

    @Test
    void captureAppliesToAuthorizedPayment() {
        PaymentIntent intent = created();
        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);
        when(repository.findById(intent.id())).thenReturn(Optional.of(intent));

        service.captured(intent.id(), "psp-1");

        ArgumentCaptor<PaymentIntent> captor = ArgumentCaptor.forClass(PaymentIntent.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(PaymentStatus.CAPTURED);
    }

    @Test
    void failAppliesToCreatedPayment() {
        PaymentIntent intent = created();
        when(repository.findById(intent.id())).thenReturn(Optional.of(intent));

        service.failed(intent.id(), "card_declined");

        ArgumentCaptor<PaymentIntent> captor = ArgumentCaptor.forClass(PaymentIntent.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(captor.getValue().failureReason()).isEqualTo("card_declined");
    }

    private static PaymentIntent created() {
        PaymentIntent intent = PaymentIntent.create(PaymentIntentId.random(), new MerchantId("merchant-1"),
                Money.of(25000, "EUR"), new IdempotencyKey("key-" + Math.random()), PSP, CLOCK);
        intent.pullEvents();
        return intent;
    }
}
