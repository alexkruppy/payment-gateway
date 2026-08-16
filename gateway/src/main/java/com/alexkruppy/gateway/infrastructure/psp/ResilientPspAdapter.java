package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.application.port.out.PspUnavailableException;
import com.alexkruppy.gateway.domain.payment.PspId;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;

/**
 * Wraps a PSP adapter with a circuit breaker and bounded retries. Open circuits
 * and exhausted retries surface as {@link PspUnavailableException}, which the
 * failover adapter turns into "try the next provider".
 */
public final class ResilientPspAdapter implements PspAdapter {

    private static final Logger log = LoggerFactory.getLogger(ResilientPspAdapter.class);

    private final PspAdapter delegate;
    private final PspId id;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;

    public ResilientPspAdapter(PspAdapter delegate, PspId id, int retryMaxAttempts, Duration retryInitialBackoff) {
        this.delegate = delegate;
        this.id = id;
        this.circuitBreaker = CircuitBreaker.of(id.value() + "-cb", CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(5))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build());
        this.retry = Retry.of(id.value() + "-retry", RetryConfig.custom()
                .maxAttempts(retryMaxAttempts)
                .waitDuration(retryInitialBackoff)
                .build());
        this.circuitBreaker.getEventPublisher()
                .onStateTransition(event -> log.info("Circuit breaker for PSP {} is now {}", id, event.getStateTransition().getToState()));
    }

    @Override
    public PspId id() {
        return id;
    }

    @Override
    public PspAuthorizeResult authorize(PspAuthorizeRequest request) throws PspUnavailableException {
        return guarded(() -> delegate.authorize(request));
    }

    @Override
    public PspCaptureResult capture(PspCaptureRequest request) throws PspUnavailableException {
        return guarded(() -> delegate.capture(request));
    }

    private <T> T guarded(java.util.function.Supplier<T> call) {
        try {
            return circuitBreaker.executeSupplier(() -> retry.executeSupplier(call));
        } catch (CallNotPermittedException e) {
            throw new PspUnavailableException("Circuit breaker is open for PSP " + id, e);
        } catch (PspUnavailableException e) {
            throw e;
        }
    }
}
