package com.sentrytx.reasoning.handler;

import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.sentrytx.reasoning.config.AwsProperties;
import com.sentrytx.reasoning.service.EscalationReasoner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Plays the part of Lambda's SQS trigger on a developer machine: waits for a message, calls the
 * same handler Lambda would, and deletes the message only if the handler succeeded.
 */
@Component
@Profile("local")
@ConditionalOnProperty(name = "sentrytx.local-poller.enabled", matchIfMissing = true)
class LocalQueuePoller implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalQueuePoller.class);

    private final SqsClient sqs;
    private final String queueName;
    private final EscalationHandler handler;

    LocalQueuePoller(SqsClient sqs, AwsProperties properties, EscalationReasoner reasoner, JsonMapper jsonMapper) {
        this.sqs = sqs;
        this.queueName = properties.escalationQueue();
        this.handler = new EscalationHandler(reasoner, jsonMapper);
    }

    @Override
    public void run(String... args) throws InterruptedException {
        log.info("Waiting for escalations on {} (Ctrl+C to stop)", queueName);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                pollOnce();
            } catch (SdkException e) {
                log.warn("Queue unavailable, trying again in 5s: {}", e.getMessage());
                Thread.sleep(5000);
            }
        }
    }

    void pollOnce() {
        String url = sqs.getQueueUrl(r -> r.queueName(queueName)).queueUrl();
        // Long polling: SQS holds the request open until a message arrives or 10s pass.
        for (Message message : sqs.receiveMessage(r -> r.queueUrl(url)
                .maxNumberOfMessages(1).waitTimeSeconds(10)).messages()) {
            SQSEvent.SQSMessage record = new SQSEvent.SQSMessage();
            record.setMessageId(message.messageId());
            record.setBody(message.body());
            SQSEvent event = new SQSEvent();
            event.setRecords(List.of(record));
            if (handler.handleRequest(event, null).getBatchItemFailures().isEmpty()) {
                sqs.deleteMessage(r -> r.queueUrl(url).receiptHandle(message.receiptHandle()));
            }
        }
    }
}
