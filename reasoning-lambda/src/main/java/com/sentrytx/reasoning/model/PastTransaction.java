package com.sentrytx.reasoning.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An earlier transaction on the same account.
 *
 * @param status  what the rules decided (CLEARED or ESCALATED)
 * @param verdict what the model decided earlier, or null. Without this, a run of stolen-card
 *                charges would look like normal history for the next one.
 */
public record PastTransaction(
        Instant timestamp,
        BigDecimal amount,
        String currency,
        String merchantId,
        EscalatedTransaction.Location location,
        String status,
        String verdict
) {
}
