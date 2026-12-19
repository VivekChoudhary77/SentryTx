package com.sentrytx.api.model;

/**
 * Lifecycle of a transaction inside SentryTx.
 * Phase 4 adds the AI verdict on top of ESCALATED.
 */
public enum TransactionStatus {

    /** Accepted by the API, not yet scored. */
    RECEIVED,

    /** Scored below the escalation threshold: no further checks. */
    CLEARED,

    /** Scored at or above the threshold: goes on to the AI reasoning step. */
    ESCALATED
}
