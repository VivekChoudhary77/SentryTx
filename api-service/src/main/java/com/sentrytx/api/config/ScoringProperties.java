package com.sentrytx.api.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Every tunable number in the rule engine, bound from {@code sentrytx.scoring.*} in
 * application.yml.
 *
 * <p>Keeping thresholds out of the rule classes means tuning (fewer false escalations,
 * a stricter velocity limit) is a config change, not a code change, and tests can build
 * rules with whatever numbers make a scenario easy to read. {@code @Validated} makes the
 * app refuse to start on a nonsensical value instead of scoring with it.
 *
 * <p>Scoring model: each rule that trips adds its {@code weight}; a transaction whose total
 * reaches {@code escalationThreshold} is escalated. With the defaults any single rule is
 * enough to escalate, but weights let you later demand two weak signals together.
 */
@Validated
@ConfigurationProperties(prefix = "sentrytx.scoring")
public record ScoringProperties(

        @Positive int escalationThreshold,

        /* How many of an account's most recent transactions the rules get to look at. */
        @Positive int historyLimit,

        @Valid @NotNull AmountOutlier amountOutlier,
        @Valid @NotNull Velocity velocity,
        @Valid @NotNull GeoJump geoJump
) {

    /**
     * @param zScoreThreshold  how many standard deviations above the account's mean counts as an outlier
     * @param minHistory       below this many past transactions the statistics are meaningless,
     *                         so the rule falls back to {@code fallbackCeiling}
     * @param fallbackCeiling  absolute amount that trips the rule for new / thin-history accounts
     */
    public record AmountOutlier(
            @Positive double zScoreThreshold,
            @Min(2) int minHistory,
            @NotNull @Positive BigDecimal fallbackCeiling,
            @Positive int weight) {
    }

    /**
     * @param window           sliding time window to count transactions in
     * @param maxTransactions  most transactions allowed inside the window, the current one included
     */
    public record Velocity(
            @NotNull Duration window,
            @Positive int maxTransactions,
            @Positive int weight) {
    }

    /**
     * @param maxSpeedKmh    implied travel speed above this is treated as impossible (airliner ≈ 900 km/h)
     * @param minDistanceKm  jumps shorter than this never trip, so GPS jitter between two quick
     *                       purchases in the same city doesn't look like supersonic travel
     */
    public record GeoJump(
            @Positive double maxSpeedKmh,
            @Positive double minDistanceKm,
            @Positive int weight) {
    }
}
