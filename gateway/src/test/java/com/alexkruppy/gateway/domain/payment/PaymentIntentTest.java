package com.alexkruppy.gateway.domain.payment;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaymentIntentTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-16T10:00:00Z"), ZoneOffset.UTC);
    private static final MerchantId MERCHANT = new MerchantId("merchant-1");
    private static final Money MONEY = Money.of(25000, "EUR");
    private static final PspId PSP = new PspId("mock-a");

    @Test
    void createEmitsPaymentIntentCreated() {
        PaymentIntent intent = PaymentIntent.create(PaymentIntentId.random(), MERCHANT, MONEY,
                new IdempotencyKey("key-1"), PSP, CLOCK);

        assertThat(intent.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(intent.pullEvents()).singleElement().isInstanceOf(PaymentIntentCreated.class);
    }

    @Test
    void authorizeTransitionsToAuthorized() {
        PaymentIntent intent = created();

        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);

        assertThat(intent.status()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(intent.pspPaymentId()).isEqualTo("psp-1");
        assertThat(intent.pullEvents()).singleElement().isInstanceOf(PaymentAuthorized.class);
    }

    @Test
    void captureRequiresAuthorized() {
        PaymentIntent intent = created();
        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);
        intent.pullEvents();

        intent.capture("psp-1", CLOCK);

        assertThat(intent.status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(intent.pullEvents()).singleElement().isInstanceOf(PaymentCaptured.class);
    }

    @Test
    void cannotCaptureWithoutAuthorization() {
        PaymentIntent intent = created();

        assertThatThrownBy(() -> intent.capture("psp-1", CLOCK))
                .isInstanceOf(IllegalPaymentStateException.class)
                .hasMessageContaining("AUTHORIZED");
    }

    @Test
    void cannotCancelAuthorizedPayment() {
        PaymentIntent intent = created();
        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);

        assertThatThrownBy(() -> intent.cancel(CLOCK))
                .isInstanceOf(IllegalPaymentStateException.class)
                .hasMessageContaining("CREATED");
    }

    @Test
    void failAllowedFromCreatedAndAuthorized() {
        PaymentIntent intent = created();
        intent.fail("card_declined", CLOCK);
        assertThat(intent.status()).isEqualTo(PaymentStatus.FAILED);

        PaymentIntent authorized = created();
        authorized.authorize(PSP, "psp-2", "auth-2", CLOCK);
        authorized.fail("capture_declined", CLOCK);
        assertThat(authorized.status()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void cannotFailCapturedPayment() {
        PaymentIntent intent = created();
        intent.authorize(PSP, "psp-1", "auth-1", CLOCK);
        intent.capture("psp-1", CLOCK);

        assertThatThrownBy(() -> intent.fail("too_late", CLOCK))
                .isInstanceOf(IllegalPaymentStateException.class);
    }

    @Test
    void restoreIsSideEffectFree() {
        PaymentIntentId id = PaymentIntentId.random();
        PaymentIntent restored = PaymentIntent.restore(id, MERCHANT, MONEY, new IdempotencyKey("key-1"),
                Instant.now(), PaymentStatus.AUTHORIZED, PSP, "psp-1", "auth-1", null);

        assertThat(restored.status()).isEqualTo(PaymentStatus.AUTHORIZED);
        assertThat(restored.pullEvents()).isEmpty();
    }

    private static PaymentIntent created() {
        PaymentIntent intent = PaymentIntent.create(PaymentIntentId.random(), MERCHANT, MONEY,
                new IdempotencyKey("key-" + Math.random()), PSP, CLOCK);
        intent.pullEvents();
        return intent;
    }
}
