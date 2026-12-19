package com.sentrytx.api.service;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionResponse;
import com.sentrytx.api.model.TransactionStatus;
import com.sentrytx.api.model.TriggeredRule;
import com.sentrytx.api.repository.InMemoryTransactionHistoryRepository;
import com.sentrytx.api.scoring.AmountOutlierRule;
import com.sentrytx.api.scoring.GeoJumpRule;
import com.sentrytx.api.scoring.RuleEngine;
import com.sentrytx.api.scoring.VelocityRule;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.List;

import static com.sentrytx.api.support.Fixtures.LONDON;
import static com.sentrytx.api.support.Fixtures.NEW_YORK;
import static com.sentrytx.api.support.Fixtures.T0;
import static com.sentrytx.api.support.Fixtures.defaultProperties;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wires the real rules, engine and in-memory repository together without Spring, to check
 * the ingest flow end to end: normalise → read history → score → save.
 */
class TransactionIngestionServiceTest {

    private final InMemoryTransactionHistoryRepository repository = new InMemoryTransactionHistoryRepository();
    private final TransactionIngestionService service = newService();

    private TransactionIngestionService newService() {
        ScoringProperties properties = defaultProperties();
        RuleEngine engine = new RuleEngine(List.of(
                new AmountOutlierRule(properties),
                new VelocityRule(properties),
                new GeoJumpRule(properties)), properties);
        return new TransactionIngestionService(engine, repository, properties, Clock.fixed(T0, ZoneOffset.UTC));
    }

    @Test
    void fillsMissingIdAndTimestamp() {
        Transaction bare = new Transaction(null, "acc-1", tx().build().amount(), "USD", null, null, null);

        TransactionResponse response = service.ingest(bare);

        assertThat(response.transactionId()).isNotBlank();
        assertThat(response.receivedAt()).isEqualTo(T0);
    }

    @Test
    void keepsCallerSuppliedIdAndTimestamp() {
        TransactionResponse response = service.ingest(tx().id("mine").at(Duration.ofDays(1)).build());

        assertThat(response.transactionId()).isEqualTo("mine");
        assertThat(response.receivedAt()).isEqualTo(T0.plus(Duration.ofDays(1)));
    }

    @Test
    void ordinaryTransactionIsClearedAndStored() {
        TransactionResponse response = service.ingest(tx().id("t1").build());

        assertThat(response.status()).isEqualTo(TransactionStatus.CLEARED);
        assertThat(response.riskScore()).isZero();
        assertThat(response.triggeredRules()).isEmpty();
        assertThat(repository.findRecentByAccount("acc-1", 10))
                .extracting(Transaction::transactionId).containsExactly("t1");
    }

    @Test
    void transactionIsNotComparedWithItself() {
        // History is read before saving. Were it the other way round, the geo rule would find
        // the London transaction itself as "previous" (0 km away) and miss the jump.
        service.ingest(tx().id("ny").location(NEW_YORK).build());
        TransactionResponse response = service.ingest(
                tx().id("london").location(LONDON).at(Duration.ofMinutes(30)).build());

        assertThat(response.status()).isEqualTo(TransactionStatus.ESCALATED);
        assertThat(response.triggeredRules()).extracting(TriggeredRule::rule).containsExactly("GEO_JUMP");
    }

    @Test
    void burstOfTransactionsEscalatesOnVelocity() {
        TransactionResponse last = null;
        for (int i = 0; i < 6; i++) {
            last = service.ingest(tx().id("burst-" + i).at(Duration.ofSeconds(i * 5L)).build());
        }

        assertThat(last.status()).isEqualTo(TransactionStatus.ESCALATED);
        assertThat(last.riskScore()).isEqualTo(50);
        assertThat(last.triggeredRules()).extracting(TriggeredRule::rule).containsExactly("VELOCITY");
    }

    @Test
    void severalRulesAddUp() {
        // Five ordinary $50 purchases in New York, one a minute
        for (int i = 0; i < 5; i++) {
            service.ingest(tx().id("normal-" + i).location(NEW_YORK).at(Duration.ofMinutes(i)).build());
        }

        // Then $3000 in London ten minutes later
        TransactionResponse response = service.ingest(
                tx().id("fraud").amount("3000").location(LONDON).at(Duration.ofMinutes(14)).build());

        assertThat(response.status()).isEqualTo(TransactionStatus.ESCALATED);
        assertThat(response.triggeredRules()).extracting(TriggeredRule::rule)
                .containsExactly("AMOUNT_OUTLIER", "GEO_JUMP");
        assertThat(response.riskScore()).isEqualTo(110);
    }
}
