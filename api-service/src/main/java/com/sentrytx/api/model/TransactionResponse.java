package com.sentrytx.api.model;

import java.time.Instant;
import java.util.List;

/**
 * What the ingest endpoint hands back: the id the caller should use to follow this
 * transaction, where it currently sits in the pipeline, and why.
 *
 * @param receivedAt     the transaction's timestamp (the caller's, or the time of receipt when omitted)
 * @param riskScore      sum of the weights of the rules that tripped
 * @param triggeredRules only the rules that tripped; empty for a cleared transaction
 */
public record TransactionResponse(
        String transactionId,
        TransactionStatus status,
        Instant receivedAt,
        int riskScore,
        List<TriggeredRule> triggeredRules
) {
}
