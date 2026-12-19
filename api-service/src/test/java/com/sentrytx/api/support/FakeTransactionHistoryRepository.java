package com.sentrytx.api.support;

import com.sentrytx.api.model.ScoredTransaction;
import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.repository.TransactionHistoryRepository;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory stand-in for DynamoDB, so the ingest flow can be tested without Docker. */
public class FakeTransactionHistoryRepository implements TransactionHistoryRepository {

    public final Map<String, ScoredTransaction> saved = new LinkedHashMap<>();

    @Override
    public void save(ScoredTransaction scored) {
        saved.put(scored.transaction().transactionId(), scored);
    }

    @Override
    public List<Transaction> findRecentByAccount(String accountId, int limit) {
        return saved.values().stream()
                .map(ScoredTransaction::transaction)
                .filter(t -> t.accountId().equals(accountId))
                .sorted(Comparator.comparing(Transaction::timestamp).reversed())
                .limit(limit)
                .toList();
    }
}
