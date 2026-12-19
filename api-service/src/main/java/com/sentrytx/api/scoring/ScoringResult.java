package com.sentrytx.api.scoring;

import java.util.List;

/**
 * The rule engine's combined verdict.
 *
 * @param score     sum of the weights of every rule that tripped
 * @param escalate  whether {@code score} reached the escalation threshold
 * @param results   every rule's result, tripped or not, in evaluation order. The passing ones
 *                  are kept because "velocity looked normal" is useful context for the LLM too.
 */
public record ScoringResult(int score, boolean escalate, List<RuleResult> results) {

    public List<RuleResult> tripped() {
        return results.stream().filter(RuleResult::tripped).toList();
    }
}
