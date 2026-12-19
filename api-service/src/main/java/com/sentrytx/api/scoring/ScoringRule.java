package com.sentrytx.api.scoring;

import com.sentrytx.api.model.Transaction;

import java.util.List;

/**
 * A cheap, deterministic fraud check. Plain Java: no model, no I/O.
 *
 * <p>Rules receive the account's history rather than fetching it, so they stay pure
 * functions of their input. That makes them trivial to unit test and means swapping the
 * in-memory store for DynamoDB in Phase 3 doesn't touch any rule.
 */
public interface ScoringRule {

    /**
     * @param transaction the incoming transaction, already normalised (id and timestamp set)
     * @param history     earlier transactions on the same account, most recent first,
     *                    never including {@code transaction} itself
     */
    RuleResult evaluate(Transaction transaction, List<Transaction> history);
}
