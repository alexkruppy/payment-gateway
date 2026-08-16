package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.PspId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.List;

/**
 * Tries PSPs in order, preferring the requested provider. A declined payment
 * is NOT retried on another PSP — the provider answered; only "unavailable"
 * failures trigger failover.
 */
public final class FailoverPspAdapter implements PspAdapter {

    private static final Logger log = LoggerFactory.getLogger(FailoverPspAdapter.class);

    private final List<PspAdapter> adapters;

    public FailoverPspAdapter(List<PspAdapter> adapters) {
        this.adapters = List.copyOf(adapters);
    }

    public List<PspId> configuredIds() {
        return adapters.stream().map(PspAdapter::id).toList();
    }

    @Override
    public PspId id() {
        return new PspId("failover");
    }

    @Override
    public PspAuthorizeResult authorize(PspAuthorizeRequest request) throws PspUnavailableException {
        for (PspAdapter adapter : ordered(request.preferredPsp())) {
            try {
                PspAuthorizeResult result = adapter.authorize(request);
                log.info("Payment {} authorized via {}", request.paymentId(), adapter.id());
                return result;
            } catch (PspUnavailableException e) {
                log.warn("PSP {} unavailable for payment {}: {}", adapter.id(), request.paymentId(), e.getMessage());
            }
        }
        throw new PspUnavailableException(
                "All PSPs unavailable for payment " + request.paymentId() + ": " + adapters);
    }

    @Override
    public PspCaptureResult capture(PspCaptureRequest request) throws PspUnavailableException {
        for (PspAdapter adapter : ordered(request.preferredPsp())) {
            try {
                PspCaptureResult result = adapter.capture(request);
                log.info("Payment {} captured via {}", request.paymentId(), adapter.id());
                return result;
            } catch (PspUnavailableException e) {
                log.warn("PSP {} unavailable for capture of {}: {}", adapter.id(), request.paymentId(), e.getMessage());
            }
        }
        throw new PspUnavailableException(
                "All PSPs unavailable for capture of payment " + request.paymentId() + ": " + adapters);
    }

    private List<PspAdapter> ordered(PspId preferred) {
        if (preferred == null) {
            return adapters;
        }
        return adapters.stream()
                .sorted(Comparator.comparingInt(adapter -> adapter.id().equals(preferred) ? 0 : 1))
                .toList();
    }
}
