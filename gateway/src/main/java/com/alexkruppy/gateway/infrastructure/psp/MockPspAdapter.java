package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

import java.util.Objects;

/**
 * Adapter for the {@code mock-psp} module. Because the mock provider supports
 * a behaviour header, several "logical PSPs" can point at the same simulator
 * with different behaviours — used to exercise decline and failover paths.
 */
public final class MockPspAdapter implements PspAdapter {

    private final PspId id;
    private final PspClient client;
    private final String mockBehavior;

    public MockPspAdapter(PspId id, PspClient client, String mockBehavior) {
        this.id = id;
        this.client = client;
        this.mockBehavior = mockBehavior;
    }

    @Override
    public PspId id() {
        return id;
    }

    @Override
    public PspAuthorizeResult authorize(PspAuthorizeRequest request) throws PspUnavailableException {
        PspClient.PspHttpResult result = client.authorize(request.paymentId(), request.money(), mockBehavior);
        return mapAuthorize(request.paymentId(), result);
    }

    @Override
    public PspCaptureResult capture(PspCaptureRequest request) throws PspUnavailableException {
        PspClient.PspHttpResult result = client.capture(request.paymentId(), request.money(), mockBehavior);
        return mapCapture(request.paymentId(), result);
    }

    private PspAuthorizeResult mapAuthorize(PaymentIntentId paymentId, PspClient.PspHttpResult result) {
        return switch (result.status()) {
            case "AUTHORIZED" -> new PspAuthorizeResult.Approved(paymentId, id, result.pspPaymentId(),
                    result.authorizationCode());
            case "DECLINED" -> new PspAuthorizeResult.Declined(paymentId,
                    Objects.requireNonNullElse(result.declineReason(), "declined"));
            case "PENDING" -> new PspAuthorizeResult.Pending(paymentId, id, result.pspPaymentId());
            default -> throw new PspUnavailableException(
                    "Unexpected authorize response '" + result.status() + "' for payment " + paymentId);
        };
    }

    private PspCaptureResult mapCapture(PaymentIntentId paymentId, PspClient.PspHttpResult result) {
        return switch (result.status()) {
            case "CAPTURED" -> new PspCaptureResult.Approved(paymentId, id, result.pspPaymentId());
            case "DECLINED", "CAPTURE_DECLINED" -> new PspCaptureResult.Declined(paymentId,
                    Objects.requireNonNullElse(result.declineReason(), "capture_declined"));
            case "PENDING", "PENDING_CAPTURE" -> new PspCaptureResult.Pending(paymentId, id);
            default -> throw new PspUnavailableException(
                    "Unexpected capture response '" + result.status() + "' for payment " + paymentId);
        };
    }
}
