package com.sentrytx.reasoning.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Tuning for the reasoning step, bound from {@code sentrytx.reasoning.*}.
 *
 * @param historyLimit how many earlier transactions the model sees
 * @param maxAttempts  most answers to ask for per message; capped because each one is billed
 */
@Validated
@ConfigurationProperties(prefix = "sentrytx.reasoning")
public record ReasoningProperties(
        @Min(1) @Max(100) int historyLimit,
        @Min(1) @Max(3) int maxAttempts,
        @NotNull @Valid CircuitBreaker circuitBreaker
) {

    /**
     * @param window             how many recent calls are judged
     * @param minCalls           calls needed before the breaker may open
     * @param failureRatePercent open at this share of failed calls
     * @param openFor            how long to stop calling before trying again
     */
    public record CircuitBreaker(
            @Min(1) int window,
            @Min(1) int minCalls,
            @Min(1) @Max(100) int failureRatePercent,
            @NotNull Duration openFor
    ) {
    }
}
