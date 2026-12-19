package com.sentrytx.api.repository;

import com.sentrytx.api.model.Transaction;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.IntStream;

import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

class InMemoryTransactionHistoryRepositoryTest {

    private final InMemoryTransactionHistoryRepository repository = new InMemoryTransactionHistoryRepository();

    @Test
    void returnsNewestFirstEvenWhenSavedOutOfOrder() {
        repository.save(tx().id("b").at(Duration.ofMinutes(2)).build());
        repository.save(tx().id("c").at(Duration.ofMinutes(3)).build());
        repository.save(tx().id("a").at(Duration.ofMinutes(1)).build());

        assertThat(repository.findRecentByAccount("acc-1", 10))
                .extracting(Transaction::transactionId)
                .containsExactly("c", "b", "a");
    }

    @Test
    void respectsLimitAndKeepsAccountsSeparate() {
        repository.save(tx().id("a1").at(Duration.ofMinutes(1)).build());
        repository.save(tx().id("a2").at(Duration.ofMinutes(2)).build());
        repository.save(tx().id("other").account("acc-2").build());

        assertThat(repository.findRecentByAccount("acc-1", 1))
                .extracting(Transaction::transactionId).containsExactly("a2");
        assertThat(repository.findRecentByAccount("acc-2", 10)).hasSize(1);
        assertThat(repository.findRecentByAccount("unknown", 10)).isEmpty();
    }

    @Test
    void capsHistoryPerAccountKeepingTheNewest() {
        int total = InMemoryTransactionHistoryRepository.MAX_PER_ACCOUNT + 10;
        IntStream.range(0, total).forEach(i ->
                repository.save(tx().id("t" + i).at(Duration.ofSeconds(i)).build()));

        var kept = repository.findRecentByAccount("acc-1", Integer.MAX_VALUE);

        assertThat(kept).hasSize(InMemoryTransactionHistoryRepository.MAX_PER_ACCOUNT);
        assertThat(kept.getFirst().transactionId()).isEqualTo("t" + (total - 1));
    }
}
