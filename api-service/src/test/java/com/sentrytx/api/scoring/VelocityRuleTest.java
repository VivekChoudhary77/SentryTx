package com.sentrytx.api.scoring;

import com.sentrytx.api.model.Transaction;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import static com.sentrytx.api.support.Fixtures.defaultProperties;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

class VelocityRuleTest {

    private final VelocityRule rule = new VelocityRule(defaultProperties());
    private final Transaction current = tx().at(Duration.ofMinutes(10)).build();

    @Test
    void firstTransactionPasses() {
        assertThat(rule.evaluate(current, List.of()).tripped()).isFalse();
    }

    @Test
    void exactlyAtTheLimitPasses() {
        // 4 earlier + current = 5, limit is 5
        RuleResult result = rule.evaluate(current, secondsBefore(5, 10, 15, 20));

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).startsWith("5 transactions");
    }

    @Test
    void overTheLimitTrips() {
        RuleResult result = rule.evaluate(current, secondsBefore(5, 10, 15, 20, 25));

        assertThat(result.tripped()).isTrue();
        assertThat(result.reason()).startsWith("6 transactions");
    }

    @Test
    void transactionsOutsideTheWindowAreNotCounted() {
        // 60 s before is exactly on the window edge: excluded; the rest are older
        RuleResult result = rule.evaluate(current, secondsBefore(5, 60, 61, 120, 300, 600));

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).startsWith("2 transactions");
    }

    @Test
    void laterTimestampsInHistoryAreNotCounted() {
        // Out-of-order arrival: history holds transactions that happened after `current`
        List<Transaction> history = IntStream.rangeClosed(1, 6)
                .mapToObj(i -> tx().at(current.timestamp().plusSeconds(i)).build())
                .toList();

        assertThat(rule.evaluate(current, history).tripped()).isFalse();
    }

    private List<Transaction> secondsBefore(int... seconds) {
        return IntStream.of(seconds)
                .mapToObj(s -> tx().at(current.timestamp().minusSeconds(s)).build())
                .toList();
    }
}
