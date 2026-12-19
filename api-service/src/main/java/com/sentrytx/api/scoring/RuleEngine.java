package com.sentrytx.api.scoring;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.Transaction;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Runs every {@link ScoringRule} and turns their results into one decision.
 *
 * <p>Spring injects all {@code ScoringRule} beans as a list (ordered by {@code @Order}), so a
 * new rule is added by writing one class; the engine never changes. Every rule runs even
 * after one trips, so the escalation carries the full picture.
 */
@Component
public class RuleEngine {

    private final List<ScoringRule> rules;
    private final int escalationThreshold;

    public RuleEngine(List<ScoringRule> rules, ScoringProperties properties) {
        this.rules = List.copyOf(rules);
        this.escalationThreshold = properties.escalationThreshold();
    }

    public ScoringResult evaluate(Transaction transaction, List<Transaction> history) {
        List<RuleResult> results = rules.stream()
                .map(rule -> rule.evaluate(transaction, history))
                .toList();

        int score = results.stream().mapToInt(RuleResult::score).sum();
        return new ScoringResult(score, score >= escalationThreshold, results);
    }
}
