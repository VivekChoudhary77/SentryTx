package com.sentrytx.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Provides the clock used to timestamp transactions that arrive without one.
 *
 * <p>Injecting a {@link Clock} instead of calling {@code Instant.now()} lets tests pin time
 * to a fixed instant, which the velocity and geo-jump rules depend on.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
