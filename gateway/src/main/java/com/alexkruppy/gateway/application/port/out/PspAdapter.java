package com.alexkruppy.gateway.application.port.out;

import com.alexkruppy.gateway.domain.payment.Money;
import com.alexkruppy.gateway.domain.payment.PaymentIntentId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Port for talking to a concrete payment service provider. Implementations
 * wrap PSP-specific HTTP APIs and translate transport failures into
 * {@link PspUnavailableException} so callers can fail over to another PSP.
 */
public interface PspAdapter {

    PspId id();

    PspAuthorizeResult authorize(PspAuthorizeRequest request) throws PspUnavailableException;

    PspCaptureResult capture(PspCaptureRequest request) throws PspUnavailableException;

    record PspAuthorizeRequest(PaymentIntentId paymentId, Money money, PspId preferredPsp) {
    }

    record PspCaptureRequest(PaymentIntentId paymentId, Money money, PspId preferredPsp) {
    }

    sealed interface PspAuthorizeResult
            permits PspAuthorizeResult.Approved, PspAuthorizeResult.Declined, PspAuthorizeResult.Pending {

        record Approved(PaymentIntentId paymentId, PspId pspId, String pspPaymentId, String authorizationCode)
                implements PspAuthorizeResult {
        }

        record Declined(PaymentIntentId paymentId, String declineReason) implements PspAuthorizeResult {
        }

        /** The PSP accepted the request and will notify the result via webhook. */
        record Pending(PaymentIntentId paymentId, PspId pspId, String pspPaymentId) implements PspAuthorizeResult {
        }
    }

    sealed interface PspCaptureResult
            permits PspCaptureResult.Approved, PspCaptureResult.Declined, PspCaptureResult.Pending {

        record Approved(PaymentIntentId paymentId, PspId pspId, String pspPaymentId) implements PspCaptureResult {
        }

        record Declined(PaymentIntentId paymentId, String declineReason) implements PspCaptureResult {
        }

        record Pending(PaymentIntentId paymentId, PspId pspId) implements PspCaptureResult {
        }
    }
}
