package com.sentrytx.api.model;

import java.util.List;

/**
 * A transaction together with the rule engine's outcome. This is what gets stored, and for
 * escalations it is also the SQS message body, so the Phase 4 consumer receives the evidence.
 */
public record ScoredTransaction(
        Transaction transaction,
        TransactionStatus status,
        int riskScore,
        List<TriggeredRule> triggeredRules
) {
}
