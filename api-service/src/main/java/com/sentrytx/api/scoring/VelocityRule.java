package com.sentrytx.api.scoring;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.Transaction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Flags a burst of transactions on one account, the classic "card testing" pattern where a
 * stolen card is hit with many small charges in quick succession.
 *
 * <p>Sliding window: counts transactions whose timestamp falls in
 * {@code (now - window, now]}, where "now" is the incoming transaction's own timestamp, not
 * the wall clock. Using event time means replaying old data scores it the same way it would
 * have been scored live.
 */
@Component
@Order(2)
public class VelocityRule implements ScoringRule {

    static final String NAME = "VELOCITY";

    private final ScoringProperties.Velocity config;

    public VelocityRule(ScoringProperties properties) {
        this.config = properties.velocity();
    }

    @Override
    public RuleResult evaluate(Transaction transaction, List<Transaction> history) {
        Instant now = transaction.timestamp();
        Instant windowStart = now.minus(config.window());

        long inWindow = 1 + history.stream()   // 1 = the transaction being scored
                .map(Transaction::timestamp)
                .filter(ts -> ts.isAfter(windowStart) && !ts.isAfter(now))
                .count();

        String measured = "%d transactions in the last %ds (limit %d)"
                .formatted(inWindow, config.window().toSeconds(), config.maxTransactions());
        return inWindow > config.maxTransactions()
                ? RuleResult.trip(NAME, config.weight(), measured)
                : RuleResult.pass(NAME, measured);
    }
}
