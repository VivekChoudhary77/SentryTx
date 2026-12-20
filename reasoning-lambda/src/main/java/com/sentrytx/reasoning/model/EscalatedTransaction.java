package com.sentrytx.reasoning.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * The SQS message written by api-service (its {@code ScoredTransaction}). Declared again here,
 * not shared, so the two modules can be deployed separately; unknown fields are ignored.
 */
public record EscalatedTransaction(
        Transaction transaction,
        int riskScore,
        List<TriggeredRule> triggeredRules
) {

    public record Transaction(
            String transactionId,
            String accountId,
            BigDecimal amount,
            String currency,
            String merchantId,
            Instant timestamp,
            Location location
    ) {
    }

    public record Location(double latitude, double longitude) {
    }

    public record TriggeredRule(String rule, String reason) {
    }
}
