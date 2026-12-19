package com.sentrytx.api.repository;

import com.sentrytx.api.model.Transaction;

import java.util.List;

/**
 * Where scored transactions are kept and where the rules get their history from.
 *
 * <p>An interface so the storage can change without the scoring code noticing: Phase 2 uses
 * {@link InMemoryTransactionHistoryRepository}; Phase 3 adds a DynamoDB implementation whose
 * table is keyed for exactly this "recent transactions for an account" query.
 */
public interface TransactionHistoryRepository {

    void save(Transaction transaction);

    /**
     * @return up to {@code limit} transactions for the account, most recent timestamp first
     */
    List<Transaction> findRecentByAccount(String accountId, int limit);
}
