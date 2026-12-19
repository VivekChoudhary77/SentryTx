package com.sentrytx.api;

import com.sentrytx.api.config.AwsProperties;
import com.sentrytx.api.model.ScoredTransaction;
import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionStatus;
import com.sentrytx.api.repository.TransactionHistoryRepository;
import com.sentrytx.api.service.TransactionIngestionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.localstack.LocalStackContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.Message;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.sentrytx.api.support.Fixtures.NEW_YORK;
import static com.sentrytx.api.support.Fixtures.tx;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs the app against a throwaway LocalStack, set up by the same init script as local
 * development, so a mismatch between that script and the code fails here.
 */
@SpringBootTest
@Testcontainers
class LocalStackIT {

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

    @Autowired
    private TransactionIngestionService service;
    @Autowired
    private TransactionHistoryRepository repository;
    @Autowired
    private DynamoDbClient dynamoDb;
    @Autowired
    private SqsClient sqs;
    @Autowired
    private JsonMapper jsonMapper;
    @Autowired
    private AwsProperties aws;

    private final String account = "acc-" + UUID.randomUUID();

    @BeforeEach
    void emptyQueue() {
        List<Message> messages;
        do {
            messages = receive(0);
        } while (!messages.isEmpty());
    }

    @Test
    void clearedTransactionIsStoredButNotQueued() {
        service.ingest(tx().id(account + "-ok").account(account).build());

        Map<String, AttributeValue> item = item(account + "-ok");
        assertThat(item.get("status").s()).isEqualTo("CLEARED");
        assertThat(item.get("riskScore").n()).isEqualTo("0");
        assertThat(receive(1)).isEmpty();
    }

    @Test
    void escalatedTransactionIsStoredAndQueuedWithItsEvidence() {
        Transaction suspicious = tx().id(account + "-big").account(account).amount("9000").location(NEW_YORK).build();

        service.ingest(suspicious);

        Map<String, AttributeValue> item = item(account + "-big");
        assertThat(item.get("status").s()).isEqualTo("ESCALATED");
        assertThat(item.get("triggeredRules").l().getFirst().m().get("rule").s()).isEqualTo("AMOUNT_OUTLIER");

        List<Message> messages = receive(5);
        assertThat(messages).hasSize(1);
        ScoredTransaction queued = jsonMapper.readValue(messages.getFirst().body(), ScoredTransaction.class);
        assertThat(queued.transaction()).usingRecursiveComparison()
                .withComparatorForType(java.math.BigDecimal::compareTo, java.math.BigDecimal.class)
                .isEqualTo(suspicious);
        assertThat(queued.status()).isEqualTo(TransactionStatus.ESCALATED);
        assertThat(queued.triggeredRules()).hasSize(1);
    }

    @Test
    void historyIsNewestFirstLimitedAndPerAccount() {
        // Half-second offsets catch timestamps that sort wrongly as text
        save("a", Duration.ZERO);
        save("c", Duration.ofSeconds(1));
        save("b", Duration.ofMillis(500));
        repository.save(new ScoredTransaction(
                tx().id(account + "-x").account(account + "-other").build(), TransactionStatus.CLEARED, 0, List.of()));

        assertThat(repository.findRecentByAccount(account, 10))
                .extracting(Transaction::transactionId)
                .containsExactly(account + "-c", account + "-b", account + "-a");
        assertThat(repository.findRecentByAccount(account, 1))
                .extracting(Transaction::transactionId)
                .containsExactly(account + "-c");
    }

    @Test
    void everyFieldSurvivesStorage() {
        Transaction original = tx().id(account + "-full").account(account).amount("12.34").location(NEW_YORK).build();

        repository.save(new ScoredTransaction(original, TransactionStatus.CLEARED, 0, List.of()));

        assertThat(repository.findRecentByAccount(account, 1)).containsExactly(original);
    }

    private void save(String suffix, Duration offset) {
        repository.save(new ScoredTransaction(
                tx().id(account + "-" + suffix).account(account).at(offset).build(),
                TransactionStatus.CLEARED, 0, List.of()));
    }

    private Map<String, AttributeValue> item(String transactionId) {
        return dynamoDb.getItem(r -> r.tableName(aws.transactionsTable())
                .key(Map.of("transactionId", AttributeValue.fromS(transactionId)))
                .consistentRead(true)).item();
    }

    private List<Message> receive(int waitSeconds) {
        String url = sqs.getQueueUrl(r -> r.queueName(aws.escalationQueue())).queueUrl();
        List<Message> messages = sqs.receiveMessage(r -> r.queueUrl(url)
                .maxNumberOfMessages(10).waitTimeSeconds(waitSeconds)).messages();
        messages.forEach(m -> sqs.deleteMessage(r -> r.queueUrl(url).receiptHandle(m.receiptHandle())));
        return messages;
    }
}
