package com.alexkruppy.gateway.infrastructure.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(GatewayProperties.class)
public class GatewayConfig {

    @Bean
    NewTopic paymentEventsTopic(GatewayProperties properties) {
        return new NewTopic(properties.topic(), 3, (short) 1);
    }
}
