package com.alexkruppy.gateway.infrastructure.psp;

import com.alexkruppy.gateway.application.port.out.PspAdapter;
import com.alexkruppy.gateway.domain.payment.PspId;
import com.alexkruppy.gateway.infrastructure.config.GatewayProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class PspConfig {

    @Bean
    FailoverPspAdapter failoverPspAdapter(GatewayProperties properties) {
        List<PspAdapter> adapters = properties.psps().stream()
                .map(psp -> buildAdapter(psp, properties))
                .toList();
        return new FailoverPspAdapter(adapters);
    }

    private PspAdapter buildAdapter(GatewayProperties.Psp psp, GatewayProperties properties) {
        PspClient client = new PspClient(psp.baseUrl(), properties.pspCall().timeout());
        MockPspAdapter mock = new MockPspAdapter(new PspId(psp.id()), client, psp.mockBehavior());
        return new ResilientPspAdapter(mock, new PspId(psp.id()),
                properties.pspCall().retryMaxAttempts(), properties.pspCall().retryInitialBackoff());
    }
}
