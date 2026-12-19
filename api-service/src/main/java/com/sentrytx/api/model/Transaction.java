package com.sentrytx.api.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * An inbound transaction to be scored.
 *
 * <p>Fields are deliberately chosen to cover what the Phase 2 rules need:
 * {@code amount} for the outlier check, {@code accountId} + {@code timestamp} for the
 * velocity check, and {@code location} + {@code timestamp} for the impossible-travel check.
 *
 * <p>{@code transactionId} and {@code timestamp} are optional on the wire; the service
 * fills them in when absent so callers can stay simple.
 *
 * <p>The size limits keep every accepted value within what DynamoDB can store.
 */
public record Transaction(

        @Size(max = 128, message = "transactionId must be at most 128 characters")
        String transactionId,

        @NotBlank(message = "accountId is required")
        @Size(max = 128, message = "accountId must be at most 128 characters")
        String accountId,

        @NotNull(message = "amount is required")
        @Positive(message = "amount must be greater than zero")
        @Digits(integer = 15, fraction = 4,
                message = "amount must have at most 15 integer and 4 decimal digits")
        BigDecimal amount,

        @NotBlank(message = "currency is required")
        @Size(min = 3, max = 3, message = "currency must be a 3-letter ISO 4217 code")
        String currency,

        @Size(max = 128, message = "merchantId must be at most 128 characters")
        String merchantId,

        Instant timestamp,

        @Valid
        GeoLocation location
) {

    /**
     * Returns a copy with the given id and timestamp, leaving every other field untouched.
     */
    public Transaction withIdentity(String resolvedId, Instant resolvedTimestamp) {
        return new Transaction(
                resolvedId, accountId, amount, currency, merchantId, resolvedTimestamp, location);
    }
}
