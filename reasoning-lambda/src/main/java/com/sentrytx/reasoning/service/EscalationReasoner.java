package com.sentrytx.reasoning.service;

import com.sentrytx.reasoning.bedrock.VerdictClient;
import com.sentrytx.reasoning.config.ReasoningProperties;
import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.repository.TransactionRepository;
import com.sentrytx.reasoning.verdict.Verdict;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;

/**
 * Handles one escalation: check it still needs a verdict, read the history, ask, store.
 *
 * <p>SQS can deliver a message twice, so the check comes first: a duplicate then costs one
 * database read instead of a paid model call. Any failure is thrown, which leaves the
 * transaction ESCALATED with no verdict. It is never cleared by accident.
 */
@Service
public class EscalationReasoner {

    private static final Logger log = LoggerFactory.getLogger(EscalationReasoner.class);

    private final TransactionRepository repository;
    private final VerdictClient verdictClient;
    private final Clock clock;
    private final int historyLimit;
    private final String model;

    public EscalationReasoner(TransactionRepository repository, VerdictClient verdictClient, Clock clock,
                              ReasoningProperties properties,
                              @Value("${spring.ai.bedrock.converse.chat.model}") String model) {
        this.repository = repository;
        this.verdictClient = verdictClient;
        this.clock = clock;
        this.historyLimit = properties.historyLimit();
        this.model = model;
    }

    public void process(EscalatedTransaction escalated) {
        String id = escalated.transaction().transactionId();
        switch (repository.stateOf(id)) {
            case MISSING -> throw new IllegalStateException("transaction is not in the table: " + id);
            case DONE -> log.info("Skipping {}: it is not waiting for a verdict", id);
            case AWAITING_VERDICT -> decide(id, escalated);
        }
    }

    private void decide(String id, EscalatedTransaction escalated) {
        var history = repository.historyBefore(escalated.transaction(), historyLimit);
        Verdict verdict = verdictClient.ask(escalated, history);
        if (repository.saveVerdict(id, verdict, model, clock.instant())) {
            log.info("Verdict for {}: {} (confidence {})", id, verdict.decision(), verdict.confidence());
        } else {
            log.info("Verdict for {} discarded: it was decided or replaced meanwhile", id);
        }
    }
}
