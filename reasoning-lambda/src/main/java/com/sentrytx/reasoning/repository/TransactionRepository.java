package com.sentrytx.reasoning.repository;

import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.model.PastTransaction;
import com.sentrytx.reasoning.verdict.Verdict;

import java.time.Instant;
import java.util.List;

public interface TransactionRepository {

    enum State { MISSING, AWAITING_VERDICT, DONE }

    State stateOf(String transactionId);

    /** Earlier transactions on the same account, newest first, without the given one. */
    List<PastTransaction> historyBefore(EscalatedTransaction.Transaction transaction, int limit);

    /** @return false if the transaction was no longer waiting for a verdict, so nothing was written */
    boolean saveVerdict(String transactionId, Verdict verdict, String model, Instant decidedAt);
}
