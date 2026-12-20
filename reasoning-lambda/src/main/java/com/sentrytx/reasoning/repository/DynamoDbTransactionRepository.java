package com.sentrytx.reasoning.repository;

import com.sentrytx.reasoning.config.AwsProperties;
import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.model.PastTransaction;
import com.sentrytx.reasoning.verdict.Verdict;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/** Reads the items api-service wrote and adds the verdict to them. */
@Repository
public class DynamoDbTransactionRepository implements TransactionRepository {

    private static final String ACCOUNT_INDEX = "account-timestamp-index";

    /** Must match api-service: the index compares these as text. */
    private static final DateTimeFormatter SORTABLE_TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC);

    private final DynamoDbClient dynamoDb;
    private final String table;

    public DynamoDbTransactionRepository(DynamoDbClient dynamoDb, AwsProperties properties) {
        this.dynamoDb = dynamoDb;
        this.table = properties.transactionsTable();
    }

    @Override
    public State stateOf(String transactionId) {
        Map<String, AttributeValue> item = dynamoDb.getItem(request -> request
                .tableName(table).key(key(transactionId)).consistentRead(true)).item();
        if (item.isEmpty()) {
            return State.MISSING;
        }
        return "ESCALATED".equals(text(item, "status")) && !item.containsKey("verdict")
                ? State.AWAITING_VERDICT : State.DONE;
    }

    @Override
    public List<PastTransaction> historyBefore(EscalatedTransaction.Transaction transaction, int limit) {
        return dynamoDb.query(request -> request
                        .tableName(table)
                        .indexName(ACCOUNT_INDEX)
                        // "timestamp" is a reserved word in DynamoDB, hence the #ts alias.
                        .keyConditionExpression("accountId = :account AND #ts <= :now")
                        .expressionAttributeNames(Map.of("#ts", "timestamp"))
                        .expressionAttributeValues(Map.of(
                                ":account", AttributeValue.fromS(transaction.accountId()),
                                ":now", AttributeValue.fromS(SORTABLE_TIMESTAMP.format(transaction.timestamp()))))
                        .scanIndexForward(false)
                        .limit(limit + 1))   // one extra, because this transaction is in there too
                .items().stream()
                .filter(item -> !transaction.transactionId().equals(text(item, "transactionId")))
                .limit(limit)
                .map(DynamoDbTransactionRepository::toPastTransaction)
                .toList();
    }

    /**
     * The condition makes the check and the write one atomic step: if the same message is
     * processed twice at once, only the first verdict is kept.
     */
    @Override
    public boolean saveVerdict(String transactionId, Verdict verdict, String model, Instant decidedAt) {
        try {
            dynamoDb.updateItem(request -> request
                    .tableName(table)
                    .key(key(transactionId))
                    .updateExpression("SET verdict = :verdict, verdictConfidence = :confidence, "
                            + "verdictReasoning = :reasoning, verdictModel = :model, verdictAt = :at")
                    .conditionExpression("#status = :escalated AND attribute_not_exists(verdict)")
                    .expressionAttributeNames(Map.of("#status", "status"))
                    .expressionAttributeValues(Map.of(
                            ":verdict", AttributeValue.fromS(verdict.decision().name()),
                            ":confidence", AttributeValue.fromN(
                                    BigDecimal.valueOf(verdict.confidence()).toPlainString()),
                            ":reasoning", AttributeValue.fromS(verdict.reasoning()),
                            ":model", AttributeValue.fromS(model),
                            ":at", AttributeValue.fromS(SORTABLE_TIMESTAMP.format(decidedAt)),
                            ":escalated", AttributeValue.fromS("ESCALATED"))));
            return true;
        } catch (ConditionalCheckFailedException e) {
            return false;
        }
    }

    private static PastTransaction toPastTransaction(Map<String, AttributeValue> item) {
        EscalatedTransaction.Location location = item.containsKey("latitude")
                ? new EscalatedTransaction.Location(
                        Double.parseDouble(item.get("latitude").n()), Double.parseDouble(item.get("longitude").n()))
                : null;
        return new PastTransaction(
                Instant.parse(text(item, "timestamp")),
                new BigDecimal(item.get("amount").n()),
                text(item, "currency"),
                text(item, "merchantId"),
                location,
                text(item, "status"),
                text(item, "verdict"));
    }

    private static Map<String, AttributeValue> key(String transactionId) {
        return Map.of("transactionId", AttributeValue.fromS(transactionId));
    }

    private static String text(Map<String, AttributeValue> item, String name) {
        AttributeValue value = item.get(name);
        return value == null ? null : value.s();
    }
}
