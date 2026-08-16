package com.alexkruppy.gateway.application.port.out;

import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.PspId;

/**
 * Chooses which PSP a payment is routed to. The default implementation
 * prefers the merchant's configured provider and falls back to the first
 * available one.
 */
public interface PspSelectionPolicy {

    PspId select(MerchantId merchantId, PspId preferredPsp);
}
