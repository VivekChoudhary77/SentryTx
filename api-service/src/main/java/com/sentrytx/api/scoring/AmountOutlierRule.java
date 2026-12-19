package com.sentrytx.api.scoring;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.Transaction;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Flags an amount that is far above what this account normally spends.
 *
 * <p>Uses a z-score: {@code (amount - mean) / standardDeviation} over the account's recent
 * amounts. A z-score of 3 means "three standard deviations above normal", which for roughly
 * bell-shaped spending happens well under 1% of the time by chance. Only the upper side is
 * checked: an unusually small purchase isn't a fraud signal.
 *
 * <p>Two guards keep the statistics honest:
 * <ul>
 *   <li>With too little history the mean and deviation are noise, so the rule falls back to
 *       a fixed ceiling instead.</li>
 *   <li>An account that always spends exactly the same has a deviation of 0, which would make
 *       any extra cent an "infinite" z-score. The deviation is floored at 10% of the mean.</li>
 * </ul>
 */
@Component
@Order(1)
public class AmountOutlierRule implements ScoringRule {

    static final String NAME = "AMOUNT_OUTLIER";
    private static final double MIN_RELATIVE_DEVIATION = 0.10;

    private final ScoringProperties.AmountOutlier config;

    public AmountOutlierRule(ScoringProperties properties) {
        this.config = properties.amountOutlier();
    }

    @Override
    public RuleResult evaluate(Transaction transaction, List<Transaction> history) {
        double amount = transaction.amount().doubleValue();
        // Amounts in other currencies aren't comparable without FX rates, so only same-currency history counts.
        double[] past = history.stream()
                .filter(t -> t.currency().equalsIgnoreCase(transaction.currency()))
                .mapToDouble(t -> t.amount().doubleValue())
                .toArray();

        if (past.length < config.minHistory()) {
            return checkFallbackCeiling(transaction, past.length);
        }

        double mean = mean(past);
        double deviation = Math.max(standardDeviation(past, mean), mean * MIN_RELATIVE_DEVIATION);
        double zScore = (amount - mean) / deviation;

        String measured = "amount %.2f vs. mean %.2f over %d transactions (z-score %.2f, limit %.2f)"
                .formatted(amount, mean, past.length, zScore, config.zScoreThreshold());
        return zScore > config.zScoreThreshold()
                ? RuleResult.trip(NAME, config.weight(), measured)
                : RuleResult.pass(NAME, measured);
    }

    private RuleResult checkFallbackCeiling(Transaction transaction, int historySize) {
        boolean over = transaction.amount().compareTo(config.fallbackCeiling()) > 0;
        String measured = "only %d past transactions; amount %s vs. fallback ceiling %s"
                .formatted(historySize, transaction.amount().toPlainString(),
                        config.fallbackCeiling().toPlainString());
        return over
                ? RuleResult.trip(NAME, config.weight(), measured)
                : RuleResult.pass(NAME, measured);
    }

    private static double mean(double[] values) {
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.length;
    }

    /** Population standard deviation: we describe this account's spending, not estimate a wider population. */
    private static double standardDeviation(double[] values, double mean) {
        double squares = 0;
        for (double v : values) {
            squares += (v - mean) * (v - mean);
        }
        return Math.sqrt(squares / values.length);
    }
}
