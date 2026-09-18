package com.sentrytx.api.model;

import java.time.Instant;

/**
 * What the ingest endpoint hands back: the id the caller should use to follow this
 * transaction, and where it currently sits in the pipeline.
 */
public record TransactionResponse(
        String transactionId,
        TransactionStatus status,
        Instant receivedAt
) {
}
