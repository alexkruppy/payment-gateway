package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspSelectionPolicy;
import com.alexkruppy.gateway.domain.payment.MerchantId;
import com.alexkruppy.gateway.domain.payment.PspId;
import org.springframework.stereotype.Component;

@Component
public class DefaultPspSelectionPolicy implements PspSelectionPolicy {

    private final FailoverPspAdapter failoverPspAdapter;

    public DefaultPspSelectionPolicy(FailoverPspAdapter failoverPspAdapter) {
        this.failoverPspAdapter = failoverPspAdapter;
    }

    @Override
    public PspId select(MerchantId merchantId, PspId preferredPsp) {
        if (preferredPsp != null && isConfigured(preferredPsp)) {
            return preferredPsp;
        }
        return failoverPspAdapter.configuredIds().get(0);
    }

    private boolean isConfigured(PspId pspId) {
        return failoverPspAdapter.configuredIds().contains(pspId);
    }
}
