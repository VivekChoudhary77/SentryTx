package com.sentrytx.api.queue;

import com.sentrytx.api.config.AwsProperties;
import com.sentrytx.api.model.ScoredTransaction;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.sqs.SqsClient;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publishes escalations to SQS as JSON.
 *
 * <p>SQS delivers <em>at least once</em>: the same message can occasionally arrive twice, so
 * the consumer must treat the transaction id as the identity of the work.
 */
@Component
public class SqsEscalationPublisher implements EscalationPublisher {

    private final SqsClient sqs;
    private final JsonMapper jsonMapper;
    private final String queueName;
    private volatile String queueUrl;

    public SqsEscalationPublisher(SqsClient sqs, JsonMapper jsonMapper, AwsProperties properties) {
        this.sqs = sqs;
        this.jsonMapper = jsonMapper;
        this.queueName = properties.escalationQueue();
    }

    @Override
    public void publish(ScoredTransaction escalated) {
        String body = jsonMapper.writeValueAsString(escalated);
        sqs.sendMessage(request -> request.queueUrl(queueUrl()).messageBody(body));
    }

    /** Looked up on first use, not at startup, so the app can start before the queue is reachable. */
    private String queueUrl() {
        if (queueUrl == null) {
            queueUrl = sqs.getQueueUrl(request -> request.queueName(queueName)).queueUrl();
        }
        return queueUrl;
    }
}
