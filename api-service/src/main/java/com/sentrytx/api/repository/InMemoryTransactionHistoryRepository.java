package com.sentrytx.api.repository;

import com.sentrytx.api.model.Transaction;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 2 stand-in for DynamoDB. History is lost on restart, which is fine for now.
 *
 * <p>Each account keeps at most {@value #MAX_PER_ACCOUNT} transactions, newest first, so
 * memory can't grow without bound however long the app runs. Updates to one account are
 * atomic ({@code compute} locks that key), and different accounts don't block each other.
 */
@Repository
public class InMemoryTransactionHistoryRepository implements TransactionHistoryRepository {

    static final int MAX_PER_ACCOUNT = 500;

    private static final Comparator<Transaction> NEWEST_FIRST =
            Comparator.comparing(Transaction::timestamp).reversed();

    private final Map<String, List<Transaction>> byAccount = new ConcurrentHashMap<>();

    @Override
    public void save(Transaction transaction) {
        byAccount.compute(transaction.accountId(), (account, existing) -> {
            List<Transaction> updated = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
            updated.add(transaction);
            // Callers may send timestamps out of order, so sort rather than assume appends are newest.
            updated.sort(NEWEST_FIRST);
            return List.copyOf(updated.subList(0, Math.min(updated.size(), MAX_PER_ACCOUNT)));
        });
    }

    @Override
    public List<Transaction> findRecentByAccount(String accountId, int limit) {
        List<Transaction> history = byAccount.getOrDefault(accountId, List.of());
        return history.subList(0, Math.min(history.size(), limit));
    }
}
