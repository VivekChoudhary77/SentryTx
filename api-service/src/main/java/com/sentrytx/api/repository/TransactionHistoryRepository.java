package com.sentrytx.api.repository;

import com.sentrytx.api.model.ScoredTransaction;
import com.sentrytx.api.model.Transaction;

import java.util.List;

/**
 * Where scored transactions are kept and where the rules get their history from.
 *
 * <p>An interface so the scoring flow can be tested without a database.
 */
public interface TransactionHistoryRepository {

    /** Stores the transaction, replacing any earlier one with the same id. */
    void save(ScoredTransaction scored);

    /**
     * @return up to {@code limit} transactions for the account, most recent timestamp first
     */
    List<Transaction> findRecentByAccount(String accountId, int limit);
}
