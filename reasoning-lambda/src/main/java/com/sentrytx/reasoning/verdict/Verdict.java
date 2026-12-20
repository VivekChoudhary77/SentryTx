package com.sentrytx.reasoning.verdict;

/**
 * The model's validated answer.
 *
 * @param confidence how sure the model says it is, 0 to 1. Not a measured probability.
 */
public record Verdict(Decision decision, double confidence, String reasoning) {

    public enum Decision {
        /** Needs a human to look at it. */
        FLAG,
        /** The account's history explains it. */
        CLEAR
    }
}
