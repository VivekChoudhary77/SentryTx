package com.sentrytx.reasoning.handler;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse;
import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse.BatchItemFailure;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.sentrytx.reasoning.ReasoningApplication;
import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.service.EscalationReasoner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * What Lambda calls with a batch of SQS messages.
 *
 * <p>Returning the ids that failed makes SQS redeliver only those. Throwing instead would
 * redeliver the whole batch, paying again for answers we already had. This needs
 * "Report batch item failures" switched on in the Lambda's SQS trigger.
 */
public class EscalationHandler implements RequestHandler<SQSEvent, SQSBatchResponse> {

    private static final Logger log = LoggerFactory.getLogger(EscalationHandler.class);

    private final EscalationReasoner reasoner;
    private final JsonMapper jsonMapper;

    /**
     * Used by Lambda. Spring starts once per Lambda instance (the "cold start") and is reused by
     * later calls. Naming a profile here switches off the {@code local} default.
     */
    public EscalationHandler() {
        this(new SpringApplicationBuilder(ReasoningApplication.class).profiles("lambda").run());
    }

    private EscalationHandler(ApplicationContext context) {
        this(context.getBean(EscalationReasoner.class), context.getBean(JsonMapper.class));
    }

    EscalationHandler(EscalationReasoner reasoner, JsonMapper jsonMapper) {
        this.reasoner = reasoner;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public SQSBatchResponse handleRequest(SQSEvent event, Context context) {
        List<BatchItemFailure> failures = new ArrayList<>();
        for (SQSEvent.SQSMessage message : event.getRecords()) {
            try {
                reasoner.process(jsonMapper.readValue(message.getBody(), EscalatedTransaction.class));
            } catch (RuntimeException e) {
                log.error("Message {} failed and will be redelivered", message.getMessageId(), e);
                failures.add(new BatchItemFailure(message.getMessageId()));
            }
        }
        return new SQSBatchResponse(failures);
    }
}
