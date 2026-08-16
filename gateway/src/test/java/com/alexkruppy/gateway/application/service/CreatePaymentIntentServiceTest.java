package com.alexkruppy.gateway.application.service;

import com.alexkruppy.gateway.application.IdempotencyConflictException;
import com.alexkruppy.gateway.application.model.CreatePaymentCommand;
import com.alexkruppy.gateway.application.model.PaymentView;
import com.alexkruppy.gateway.application.port.out.DomainEventPublisher;
import com.alexkruppy.gateway.application.port.out.IdempotencyStore;
import com.alexkruppy.gateway.application.port.out.PspCommandScheduler;
import com.alexkruppy.gateway.application.port.out.PspSelectionPolicy;
import com.alexkruppy.gateway.domain.payment.IdempotencyKey;
import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntent;
import com.alexkruppy.gateway.domain.payment.PaymentIntentRepository;
import com.alexkruppy.gateway.domain.payment.PaymentStatus;
import com.alexkruppy.gateway.domain.payment.PspId;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreatePaymentIntentServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-16T10:00:00Z"), ZoneOffset.UTC);
    private static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private final PaymentIntentRepository repository = mock(PaymentIntentRepository.class);
    private final DomainEventPublisher publisher = mock(DomainEventPublisher.class);
    private final PspCommandScheduler scheduler = mock(PspCommandScheduler.class);
    private final PspSelectionPolicy selection = mock(PspSelectionPolicy.class);
    private final IdempotencyStore store = mock(IdempotencyStore.class);

    private final CreatePaymentIntentService service = new CreatePaymentIntentService(store, MAPPER,
            repository, publisher, scheduler, selection, CLOCK);

    @Test
    void createsPaymentAndSchedulesAuthorization() {
        when(selection.select(any(), any())).thenReturn(new PspId("mock-a"));
        when(store.tryReserve(any(), any())).thenReturn(true);

        PaymentView view = service.create(command(), new IdempotencyKey("key-1"));

        assertThat(view.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(view.amountMinor()).isEqualTo(25000);
        verify(repository).save(any());
        verify(publisher).publish(any(), any());
        verify(scheduler).scheduleAuthorize(any(), any(), any());
        verify(store).complete(any(), any());
    }

    @Test
    void replaysStoredResponseForDuplicateKey() throws Exception {
        PaymentView original = new PaymentView(UUID.randomUUID(), "merchant-1", 25000, "EUR",
                PaymentStatus.CREATED, "mock-a", null, null, null, CLOCK.instant());
        IdempotencyKey key = new IdempotencyKey("key-1");
        String hash = sha256Hex(MAPPER.writeValueAsBytes(command()));
        when(store.tryReserve(eq(key), eq(hash))).thenReturn(false);
        when(store.findByKey(key)).thenReturn(Optional.of(
                new IdempotencyStore.IdempotencyEntry(hash, MAPPER.writeValueAsString(original))));

        PaymentView view = service.create(command(), key);

        assertThat(view.id()).isEqualTo(original.id());
        verify(repository, never()).save(any());
        verify(store, never()).complete(any(), any());
    }

    @Test
    void rejectsSameKeyWithDifferentPayload() {
        IdempotencyKey key = new IdempotencyKey("key-1");
        when(store.tryReserve(eq(key), any())).thenReturn(false);
        when(store.findByKey(key)).thenReturn(Optional.of(
                new IdempotencyStore.IdempotencyEntry("other-hash", "{}")));

        assertThatThrownBy(() -> service.create(command(), key))
                .isInstanceOf(IdempotencyConflictException.class);
    }

    @Test
    void usesPreferredPsp() {
        when(selection.select(any(), any())).thenReturn(new PspId("mock-a"));
        when(store.tryReserve(any(), any())).thenReturn(true);
        ArgumentCaptor<PaymentIntent> captor = ArgumentCaptor.forClass(PaymentIntent.class);

        service.create(command(), new IdempotencyKey("key-2"));

        verify(repository).save(captor.capture());
        assertThat(captor.getValue().pspId()).isEqualTo(new PspId("mock-a"));
    }

    private static CreatePaymentCommand command() {
        return new CreatePaymentCommand(new MerchantId("merchant-1"), Money.of(25000, "EUR"),
                new PspId("mock-a"));
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
