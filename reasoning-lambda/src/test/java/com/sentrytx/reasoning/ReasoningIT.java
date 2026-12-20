package com.sentrytx.reasoning;

import com.sentrytx.reasoning.config.AwsProperties;
import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.model.PastTransaction;
import com.sentrytx.reasoning.repository.TransactionRepository;
import com.sentrytx.reasoning.service.EscalationReasoner;
import com.sentrytx.reasoning.verdict.Verdict;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sentrytx.reasoning.support.Fixtures.FLAG;
import static com.sentrytx.reasoning.support.Fixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The whole module against a real DynamoDB API (LocalStack). Only the paid model is mocked. */
@SpringBootTest(properties = {"sentrytx.local-poller.enabled=false", "spring.ai.model.chat=none"})
@Testcontainers
class ReasoningIT {

    @Container
    static final LocalStackContainer LOCALSTACK =
            new LocalStackContainer(DockerImageName.parse("localstack/localstack:4.14.0"))
                    .withServices("sqs", "dynamodb")
                    .withCopyFileToContainer(
                            MountableFile.forHostPath("../local/localstack-init/01-create-resources.sh", 0755),
                            "/etc/localstack/init/ready.d/01-create-resources.sh")
                    .waitingFor(Wait.forHttp("/_localstack/init/ready")
                            .forPort(4566)
                            .forResponsePredicate(body -> body.contains("SUCCESSFUL"))
                            .withStartupTimeout(Duration.ofMinutes(2)));

    @DynamicPropertySource
    static void localStackEndpoint(DynamicPropertyRegistry registry) {
        registry.add("sentrytx.aws.endpoint", LOCALSTACK::getEndpoint);
    }

    @MockitoBean
    private ChatModel chatModel;
    @Autowired
    private EscalationReasoner reasoner;
    @Autowired
    private TransactionRepository repository;
    @Autowired
    private DynamoDbClient dynamoDb;
    @Autowired
    private AwsProperties aws;
    @Autowired
    private JsonMapper jsonMapper;

    private final String account = "acc-" + UUID.randomUUID();

    /** The body is written out by hand, in exactly the form api-service sends. */
    private EscalatedTransaction message(String id) {
        return jsonMapper.readValue("""
                {"transaction":{"transactionId":"%s","accountId":"%s","amount":9000,"currency":"USD",
                 "merchantId":"shop","timestamp":"2026-12-19T12:00:00Z","location":{"latitude":40.7,"longitude":-74.0}},
                 "status":"ESCALATED","riskScore":50,
                 "triggeredRules":[{"rule":"AMOUNT_OUTLIER","reason":"amount 9000 exceeds 5000"}]}
                """.formatted(id, account), EscalatedTransaction.class);
    }

    @Test
    void addsTheVerdictOnceAndKeepsTheOriginalItem() {
        String id = account + "-1";
        put(id, "2026-12-19T12:00:00.000000000Z", "ESCALATED");
        when(chatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(FLAG)))));

        reasoner.process(message(id));
        reasoner.process(message(id));   // SQS delivered it twice

        verify(chatModel, times(1)).call(any(Prompt.class));
        Map<String, AttributeValue> item = item(id);
        assertThat(item.get("verdict").s()).isEqualTo("FLAG");
        assertThat(item.get("verdictConfidence").n()).isEqualTo("0.9");
        assertThat(item.get("verdictReasoning").s()).isEqualTo("Unlike past spending.");
        assertThat(item.get("status").s()).isEqualTo("ESCALATED");
        assertThat(item.get("amount").n()).isEqualTo("9000");
    }

    @Test
    void verdictIsOnlyWrittenToATransactionWaitingForOne() {
        Verdict verdict = new Verdict(Verdict.Decision.CLEAR, 1, "ok");
        put(account + "-cleared", "2026-12-19T12:00:00.000000000Z", "CLEARED");

        assertThat(repository.saveVerdict(account + "-cleared", verdict, "m", NOW)).isFalse();
        assertThat(repository.saveVerdict(account + "-missing", verdict, "m", NOW)).isFalse();
        assertThat(item(account + "-missing")).isEmpty();
    }

    @Test
    void historyIsEarlierTransactionsNewestFirstWithoutTheCurrentOne() {
        put(account + "-old", "2026-12-19T10:00:00.000000000Z", "CLEARED");
        put(account + "-recent", "2026-12-19T11:00:00.000000000Z", "ESCALATED");
        put(account + "-now", "2026-12-19T12:00:00.000000000Z", "ESCALATED");
        put(account + "-later", "2026-12-19T13:00:00.000000000Z", "CLEARED");
        var current = message(account + "-now").transaction();

        assertThat(repository.historyBefore(current, 10))
                .extracting(PastTransaction::status).containsExactly("ESCALATED", "CLEARED");
        assertThat(repository.historyBefore(current, 1))
                .extracting(PastTransaction::status).containsExactly("ESCALATED");
    }

    private void put(String id, String timestamp, String status) {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("transactionId", AttributeValue.fromS(id));
        item.put("accountId", AttributeValue.fromS(account));
        item.put("timestamp", AttributeValue.fromS(timestamp));
        item.put("amount", AttributeValue.fromN("9000"));
        item.put("currency", AttributeValue.fromS("USD"));
        item.put("status", AttributeValue.fromS(status));
        dynamoDb.putItem(r -> r.tableName(aws.transactionsTable()).item(item));
    }

    private Map<String, AttributeValue> item(String id) {
        return dynamoDb.getItem(r -> r.tableName(aws.transactionsTable())
                .key(Map.of("transactionId", AttributeValue.fromS(id))).consistentRead(true)).item();
    }
}
