package com.sentrytx.api.model;

/**
 * Lifecycle of a transaction inside SentryTx.
 * Phase 2 adds CLEARED and ESCALATED once the rule engine can decide.
 */
public enum TransactionStatus {

    /** Accepted by the API, not yet scored. */
    RECEIVED
}
