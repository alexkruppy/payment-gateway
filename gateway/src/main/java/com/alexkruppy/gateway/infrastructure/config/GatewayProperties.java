package com.alexkruppy.gateway.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "gateway")
public record GatewayProperties(
        String topic,
        Outbox outbox,
        PspCall pspCall,
        List<Psp> psps) {

    public record Outbox(int batchSize, Duration pollInterval, int maxAttempts, Duration backoff) {
    }

    public record PspCall(Duration timeout, int retryMaxAttempts, Duration retryInitialBackoff) {
    }

    /**
     * @param id            logical PSP identifier used in routing and webhooks
     * @param baseUrl       base URL of the PSP HTTP API
     * @param webhookSecret shared secret used to verify PSP webhook signatures
     * @param mockBehavior  behaviour injected into the mock PSP via a header; leave null for real providers
     */
    public record Psp(String id, String baseUrl, String webhookSecret, String mockBehavior) {
    }
}
