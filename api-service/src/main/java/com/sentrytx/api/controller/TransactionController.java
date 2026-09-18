package com.sentrytx.api.controller;

import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionResponse;
import com.sentrytx.api.service.TransactionIngestionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ingest endpoint for transactions awaiting a fraud decision.
 */
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionIngestionService ingestionService;

    public TransactionController(TransactionIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    /**
     * Accepts a transaction for scoring.
     *
     * <p>Returns 202 Accepted rather than 200/201 because from Phase 3 onward the real
     * outcome (the escalation verdict) is produced asynchronously. Committing to 202 now
     * means the contract does not change when the queue and Lambda arrive.
     */
    @PostMapping
    public ResponseEntity<TransactionResponse> ingest(@Valid @RequestBody Transaction transaction) {
        TransactionResponse response = ingestionService.ingest(transaction);
        return ResponseEntity.accepted().body(response);
    }
}
