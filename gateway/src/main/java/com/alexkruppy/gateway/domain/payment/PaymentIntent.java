package com.alexkruppy.gateway.domain.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Root aggregate for a single payment intent: the money to collect, the
 * provider it is routed to and the lifecycle state machine.
 *
 * <p>State transitions are guarded — a payment must be CREATED to be
 * authorized, AUTHORIZED to be captured, etc. External PSP results are applied
 * through {@link #authorize}, {@link #capture} and {@link #fail}; these are
 * idempotent at the application layer.</p>
 */
public final class PaymentIntent {

    private final PaymentIntentId id;
    private final MerchantId merchantId;
    private final Money money;
    private final IdempotencyKey idempotencyKey;
    private final Instant createdAt;
    private PaymentStatus status;
    private PspId pspId;
    private String pspPaymentId;
    private String authorizationCode;
    private String failureReason;
    private final List<PaymentDomainEvent> events = new ArrayList<>();

    private PaymentIntent(PaymentIntentId id, MerchantId merchantId, Money money, IdempotencyKey idempotencyKey,
                          Instant createdAt, PaymentStatus status, PspId pspId, String pspPaymentId,
                          String authorizationCode, String failureReason) {
        this.id = id;
        this.merchantId = merchantId;
        this.money = money;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
        this.status = status;
        this.pspId = pspId;
        this.pspPaymentId = pspPaymentId;
        this.authorizationCode = authorizationCode;
        this.failureReason = failureReason;
    }

    public static PaymentIntent create(PaymentIntentId id, MerchantId merchantId, Money money,
                                       IdempotencyKey idempotencyKey, PspId pspId, Clock clock) {
        PaymentIntent intent = new PaymentIntent(id, merchantId, money, idempotencyKey, clock.instant(),
                PaymentStatus.CREATED, pspId, null, null, null);
        intent.events.add(new PaymentIntentCreated(id, merchantId, money, idempotencyKey, pspId, clock.instant()));
        return intent;
    }

    /**
     * Rehydrates an aggregate from persistence. Side-effect free: no events are
     * recorded on restore, only on actual state changes.
     */
    public static PaymentIntent restore(PaymentIntentId id, MerchantId merchantId, Money money,
                                        IdempotencyKey idempotencyKey, Instant createdAt, PaymentStatus status,
                                        PspId pspId, String pspPaymentId, String authorizationCode,
                                        String failureReason) {
        return new PaymentIntent(id, merchantId, money, idempotencyKey, createdAt, status, pspId,
                pspPaymentId, authorizationCode, failureReason);
    }

    public void authorize(PspId pspId, String pspPaymentId, String authorizationCode, Clock clock) {
        requireStatus(PaymentStatus.CREATED, "only a CREATED payment can be authorized");
        Objects.requireNonNull(pspPaymentId, "pspPaymentId");
        Objects.requireNonNull(authorizationCode, "authorizationCode");
        this.pspId = pspId;
        this.pspPaymentId = pspPaymentId;
        this.authorizationCode = authorizationCode;
        this.status = PaymentStatus.AUTHORIZED;
        events.add(new PaymentAuthorized(id, pspId, pspPaymentId, authorizationCode, money, clock.instant()));
    }

    public void capture(String pspPaymentId, Clock clock) {
        requireStatus(PaymentStatus.AUTHORIZED, "only an AUTHORIZED payment can be captured");
        Objects.requireNonNull(pspPaymentId, "pspPaymentId");
        this.pspPaymentId = pspPaymentId;
        this.status = PaymentStatus.CAPTURED;
        events.add(new PaymentCaptured(id, pspPaymentId, money, clock.instant()));
    }

    public void fail(String reason, Clock clock) {
        Objects.requireNonNull(reason, "reason");
        requireStatus(PaymentStatus.CREATED, PaymentStatus.AUTHORIZED,
                "only a CREATED or AUTHORIZED payment can be failed");
        this.failureReason = reason;
        this.status = PaymentStatus.FAILED;
        events.add(new PaymentFailed(id, reason, money, clock.instant()));
    }

    public void cancel(Clock clock) {
        requireStatus(PaymentStatus.CREATED, "only a CREATED payment can be cancelled");
        this.status = PaymentStatus.CANCELLED;
        events.add(new PaymentCancelled(id, money, clock.instant()));
    }

    private void requireStatus(PaymentStatus expected, String message) {
        requireStatus(expected, expected, message);
    }

    private void requireStatus(PaymentStatus first, PaymentStatus second, String message) {
        if (status != first && status != second) {
            throw new IllegalPaymentStateException("Payment " + id + " is " + status + ": " + message);
        }
    }

    public List<PaymentDomainEvent> pullEvents() {
        List<PaymentDomainEvent> snapshot = Collections.unmodifiableList(new ArrayList<>(events));
        events.clear();
        return snapshot;
    }

    public PaymentIntentId id() {
        return id;
    }

    public MerchantId merchantId() {
        return merchantId;
    }

    public Money money() {
        return money;
    }

    public IdempotencyKey idempotencyKey() {
        return idempotencyKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public PaymentStatus status() {
        return status;
    }

    public PspId pspId() {
        return pspId;
    }

    public String pspPaymentId() {
        return pspPaymentId;
    }

    public String authorizationCode() {
        return authorizationCode;
    }

    public String failureReason() {
        return failureReason;
    }
}
