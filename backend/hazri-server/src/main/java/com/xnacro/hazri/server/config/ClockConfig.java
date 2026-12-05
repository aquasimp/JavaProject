package com.xnacro.hazri.server.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Provides the single authoritative UTC {@link Clock} bean injected across all services.
 */
@Configuration
@EnableConfigurationProperties(HazriProperties.class)
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
