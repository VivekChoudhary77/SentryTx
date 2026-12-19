package com.sentrytx.api.scoring;

/**
 * One rule's opinion about one transaction.
 *
 * <p>{@code reason} is written for a human (and, from Phase 4, for the LLM prompt): it says
 * what the rule measured, not just that it fired, so the escalation carries its evidence.
 *
 * @param rule    stable rule name, e.g. {@code AMOUNT_OUTLIER}
 * @param tripped whether the rule considers the transaction suspicious
 * @param score   points this result adds to the total (0 when not tripped)
 * @param reason  human-readable explanation of what was measured
 */
public record RuleResult(String rule, boolean tripped, int score, String reason) {

    public static RuleResult pass(String rule, String reason) {
        return new RuleResult(rule, false, 0, reason);
    }

    public static RuleResult trip(String rule, int weight, String reason) {
        return new RuleResult(rule, true, weight, reason);
    }
}
