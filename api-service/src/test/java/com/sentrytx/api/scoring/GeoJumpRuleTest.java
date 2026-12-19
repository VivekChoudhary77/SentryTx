package com.sentrytx.api.scoring;

import com.sentrytx.api.model.Transaction;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static com.sentrytx.api.support.Fixtures.BOSTON;
import static com.sentrytx.api.support.Fixtures.LONDON;
import static com.sentrytx.api.support.Fixtures.MIDTOWN;
import static com.sentrytx.api.support.Fixtures.NEW_YORK;
import static com.sentrytx.api.support.Fixtures.defaultProperties;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GeoJumpRuleTest {

    private final GeoJumpRule rule = new GeoJumpRule(defaultProperties());
    private final Transaction inNewYork = tx().id("prev").location(NEW_YORK).build();

    @Test
    void haversineMatchesKnownDistance() {
        // New York ↔ London great-circle distance is ≈ 5570 km
        assertThat(GeoJumpRule.haversineKm(NEW_YORK, LONDON)).isCloseTo(5570, within(15.0));
    }

    @Test
    void transactionWithoutLocationPasses() {
        RuleResult result = rule.evaluate(tx().build(), List.of(inNewYork));

        assertThat(result.tripped()).isFalse();
    }

    @Test
    void noEarlierLocatedTransactionPasses() {
        Transaction unlocated = tx().build();

        RuleResult result = rule.evaluate(
                tx().location(LONDON).at(Duration.ofHours(1)).build(), List.of(unlocated));

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).contains("no earlier located transaction");
    }

    @Test
    void newYorkToLondonInAnHourTrips() {
        RuleResult result = rule.evaluate(
                tx().location(LONDON).at(Duration.ofHours(1)).build(), List.of(inNewYork));

        assertThat(result.tripped()).isTrue();
        assertThat(result.score()).isEqualTo(60);
        assertThat(result.reason()).contains("prev");
    }

    @Test
    void newYorkToLondonAfterTenHoursPasses() {
        RuleResult result = rule.evaluate(
                tx().location(LONDON).at(Duration.ofHours(10)).build(), List.of(inNewYork));

        assertThat(result.tripped()).isFalse();
    }

    @Test
    void newYorkToBostonInTwoHoursPasses() {
        RuleResult result = rule.evaluate(
                tx().location(BOSTON).at(Duration.ofHours(2)).build(), List.of(inNewYork));

        assertThat(result.tripped()).isFalse();
    }

    @Test
    void sameTimestampFarApartTrips() {
        RuleResult result = rule.evaluate(tx().location(BOSTON).build(), List.of(inNewYork));

        assertThat(result.tripped()).isTrue();
        assertThat(result.reason()).contains("∞");
    }

    @Test
    void sameCityWithinSecondsPasses() {
        // ≈ 2.6 km in 10 s is ~900 km/h on paper, but under the minimum distance
        RuleResult result = rule.evaluate(
                tx().location(MIDTOWN).at(Duration.ofSeconds(10)).build(), List.of(inNewYork));

        assertThat(result.tripped()).isFalse();
        assertThat(result.reason()).contains("minimum");
    }

    @Test
    void comparesWithMostRecentEarlierLocation() {
        // History is newest first: Boston 1h ago is the right comparison, not New York 5h ago
        List<Transaction> history = List.of(
                tx().id("boston").location(BOSTON).at(Duration.ofHours(4)).build(),
                tx().id("ny").location(NEW_YORK).build());

        RuleResult result = rule.evaluate(
                tx().location(LONDON).at(Duration.ofHours(5)).build(), history);

        assertThat(result.tripped()).isTrue();
        assertThat(result.reason()).contains("boston");
    }
}
