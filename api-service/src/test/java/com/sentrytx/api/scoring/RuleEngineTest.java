package com.sentrytx.api.scoring;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sentrytx.api.support.Fixtures.defaultProperties;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

class RuleEngineTest {

    private static ScoringRule fixed(RuleResult result) {
        return (transaction, history) -> result;
    }

    @Test
    void nothingTrippedClears() {
        RuleEngine engine = new RuleEngine(List.of(
                fixed(RuleResult.pass("A", "ok")),
                fixed(RuleResult.pass("B", "ok"))), defaultProperties());

        ScoringResult result = engine.evaluate(tx().build(), List.of());

        assertThat(result.score()).isZero();
        assertThat(result.escalate()).isFalse();
        assertThat(result.tripped()).isEmpty();
        assertThat(result.results()).hasSize(2);
    }

    @Test
    void scoreBelowThresholdClears() {
        RuleEngine engine = new RuleEngine(List.of(
                fixed(RuleResult.trip("A", 49, "weak"))), defaultProperties());

        ScoringResult result = engine.evaluate(tx().build(), List.of());

        assertThat(result.score()).isEqualTo(49);
        assertThat(result.escalate()).isFalse();
    }

    @Test
    void weightsAddUpAndEscalateAtThreshold() {
        RuleEngine engine = new RuleEngine(List.of(
                fixed(RuleResult.trip("A", 25, "weak")),
                fixed(RuleResult.pass("B", "ok")),
                fixed(RuleResult.trip("C", 25, "weak"))), defaultProperties());

        ScoringResult result = engine.evaluate(tx().build(), List.of());

        assertThat(result.score()).isEqualTo(50);
        assertThat(result.escalate()).isTrue();
        assertThat(result.tripped()).extracting(RuleResult::rule).containsExactly("A", "C");
    }
}
