package com.sentrytx.api.service;

import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionResponse;
import com.sentrytx.api.model.TransactionStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Normalises an inbound transaction and hands back an acknowledgement.
 *
 * <p>This is the seam where later phases plug in: Phase 2 runs the rule engine here,
 * Phase 3 writes to DynamoDB and publishes escalations to SQS. Keeping it out of the
 * controller means none of that touches the HTTP layer.
 */
@Service
public class TransactionIngestionService {

    private static final Logger log = LoggerFactory.getLogger(TransactionIngestionService.class);

    public TransactionResponse ingest(Transaction transaction) {
        String transactionId = hasText(transaction.transactionId())
                ? transaction.transactionId()
                : UUID.randomUUID().toString();

        Instant timestamp = transaction.timestamp() != null
                ? transaction.timestamp()
                : Instant.now();

        Transaction normalised = transaction.withIdentity(transactionId, timestamp);

        log.info("Received transaction id={} account={} amount={} {}",
                normalised.transactionId(),
                normalised.accountId(),
                normalised.amount(),
                normalised.currency());

        return new TransactionResponse(
                normalised.transactionId(), TransactionStatus.RECEIVED, normalised.timestamp());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
