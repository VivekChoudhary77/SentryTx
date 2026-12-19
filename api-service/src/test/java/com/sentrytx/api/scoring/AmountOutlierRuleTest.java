package com.sentrytx.api.scoring;

import com.sentrytx.api.model.Transaction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static com.sentrytx.api.support.Fixtures.defaultProperties;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

class AmountOutlierRuleTest {

    private final AmountOutlierRule rule = new AmountOutlierRule(defaultProperties());

    @Test
    void thinHistoryUnderFallbackCeilingPasses() {
        RuleResult result = rule.evaluate(tx().amount("4999.99").build(), List.of());

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).contains("fallback ceiling");
    }

    @Test
    void thinHistoryOverFallbackCeilingTrips() {
        RuleResult result = rule.evaluate(tx().amount("5000.01").build(), amounts("20", "30"));

        assertThat(result.tripped()).isTrue();
        assertThat(result.score()).isEqualTo(50);
    }

    @Test
    void amountWithinNormalSpendPasses() {
        // mean 50, population std dev ≈ 14.1 → 80 is z ≈ 2.1
        RuleResult result = rule.evaluate(tx().amount("80").build(), amounts("30", "40", "50", "60", "70"));

        assertThat(result.tripped()).isFalse();
    }

    @Test
    void amountFarAboveNormalSpendTrips() {
        RuleResult result = rule.evaluate(tx().amount("900").build(), amounts("30", "40", "50", "60", "70"));

        assertThat(result.tripped()).isTrue();
        assertThat(result.reason()).contains("z-score");
    }

    @Test
    void perfectlyRegularAccountDoesNotTripOnSmallChange() {
        // std dev is 0 here; without the floor 25.01 would be an infinite z-score
        RuleResult result = rule.evaluate(tx().amount("25.01").build(),
                amounts("25", "25", "25", "25", "25"));

        assertThat(result.tripped()).isFalse();
    }

    @Test
    void perfectlyRegularAccountStillTripsOnLargeJump() {
        RuleResult result = rule.evaluate(tx().amount("100").build(),
                amounts("25", "25", "25", "25", "25"));

        assertThat(result.tripped()).isTrue();
    }

    @Test
    void historyInOtherCurrenciesIsIgnored() {
        List<Transaction> euroHistory = Stream.of("10", "10", "10", "10", "10")
                .map(a -> tx().amount(a).currency("EUR").build())
                .toList();

        // No USD history → fallback ceiling, which 900 is well under
        RuleResult result = rule.evaluate(tx().amount("900").build(), euroHistory);

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).contains("only 0 past transactions");
    }

    private static List<Transaction> amounts(String... values) {
        return Stream.of(values).map(v -> tx().amount(v).build()).toList();
    }
}
