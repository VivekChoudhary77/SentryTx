package com.sentrytx.api.service;

import com.sentrytx.api.config.ScoringProperties;
import com.sentrytx.api.model.ScoredTransaction;
import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionResponse;
import com.sentrytx.api.model.TransactionStatus;
import com.sentrytx.api.model.TriggeredRule;
import com.sentrytx.api.queue.EscalationPublisher;
import com.sentrytx.api.repository.TransactionHistoryRepository;
import com.sentrytx.api.scoring.RuleEngine;
import com.sentrytx.api.scoring.ScoringResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Normalises an inbound transaction, scores it, stores it, queues it if suspicious, and
 * hands back an acknowledgement.
 *
 * <p>Order matters. History is read <em>before</em> saving, so a transaction is never compared
 * against itself. Saving happens <em>before</em> publishing, so the queue consumer always finds
 * the stored transaction. If publishing fails the caller gets an error and can retry with the
 * same transactionId: the save is simply repeated and the message is sent.
 */
@Service
public class TransactionIngestionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionIngestionService.class);

    private final RuleEngine ruleEngine;
    private final TransactionHistoryRepository repository;
    private final EscalationPublisher escalationPublisher;
    private final int historyLimit;
    private final Clock clock;

    public TransactionIngestionService(
            RuleEngine ruleEngine,
            TransactionHistoryRepository repository,
            EscalationPublisher escalationPublisher,
            ScoringProperties properties,
            Clock clock) {
        this.ruleEngine = ruleEngine;
        this.repository = repository;
        this.escalationPublisher = escalationPublisher;
        this.historyLimit = properties.historyLimit();
        this.clock = clock;
    }

    public TransactionResponse ingest(Transaction transaction) {
        Transaction normalised = normalise(transaction);

        List<Transaction> history = repository
                .findRecentByAccount(normalised.accountId(), historyLimit).stream()
                // A retried request is already stored; don't score it against itself.
                .filter(past -> !past.transactionId().equals(normalised.transactionId()))
                .toList();
        ScoringResult scoring = ruleEngine.evaluate(normalised, history);

        TransactionStatus status = scoring.escalate() ? TransactionStatus.ESCALATED : TransactionStatus.CLEARED;
        List<TriggeredRule> triggered = scoring.tripped().stream()
                .map(r -> new TriggeredRule(r.rule(), r.reason()))
                .toList();

        ScoredTransaction scored = new ScoredTransaction(normalised, status, scoring.score(), triggered);
        repository.save(scored);
        if (status == TransactionStatus.ESCALATED) {
            escalationPublisher.publish(scored);
        }

        log.info("Scored transaction id={} account={} amount={} {} score={} status={} rules={}",
                normalised.transactionId(), normalised.accountId(), normalised.amount(),
                normalised.currency(), scoring.score(), status,
                triggered.stream().map(TriggeredRule::rule).toList());

        return new TransactionResponse(
                normalised.transactionId(), status, normalised.timestamp(), scoring.score(), triggered);
    }

    private Transaction normalise(Transaction transaction) {
        String transactionId = hasText(transaction.transactionId())
                ? transaction.transactionId()
                : UUID.randomUUID().toString();

        Instant timestamp = transaction.timestamp() != null
                ? transaction.timestamp()
                : clock.instant();

        return transaction.withIdentity(transactionId, timestamp);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
