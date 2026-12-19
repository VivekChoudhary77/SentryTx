package com.sentrytx.api.repository;

import com.sentrytx.api.config.AwsProperties;
import com.sentrytx.api.model.GeoLocation;
import com.sentrytx.api.model.ScoredTransaction;
import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TriggeredRule;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stores transactions in DynamoDB (table layout: local/localstack-init).
 *
 * <p>The table is keyed by {@code transactionId}. "Recent transactions for an account" goes
 * through a secondary index keyed by {@code accountId} and sorted by {@code timestamp}, so
 * DynamoDB reads only the rows needed instead of scanning the table.
 *
 * <p>Index reads are <em>eventually consistent</em>: a write normally shows up within
 * milliseconds, but two near-simultaneous requests may not see each other.
 */
@Repository
public class DynamoDbTransactionHistoryRepository implements TransactionHistoryRepository {

    static final String ACCOUNT_INDEX = "account-timestamp-index";

    /**
     * DynamoDB sorts strings character by character, so every timestamp needs the same width.
     * {@code Instant.toString()} drops trailing zeros, which would sort 12:00:00.5 before 12:00:00.
     */
    private static final DateTimeFormatter SORTABLE_TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC);

    private final DynamoDbClient dynamoDb;
    private final String table;

    public DynamoDbTransactionHistoryRepository(DynamoDbClient dynamoDb, AwsProperties properties) {
        this.dynamoDb = dynamoDb;
        this.table = properties.transactionsTable();
    }

    @Override
    public void save(ScoredTransaction scored) {
        dynamoDb.putItem(request -> request.tableName(table).item(toItem(scored)));
    }

    @Override
    public List<Transaction> findRecentByAccount(String accountId, int limit) {
        return dynamoDb.query(request -> request
                        .tableName(table)
                        .indexName(ACCOUNT_INDEX)
                        .keyConditionExpression("accountId = :account")
                        .expressionAttributeValues(Map.of(":account", string(accountId)))
                        .scanIndexForward(false)   // descending sort key: newest first
                        .limit(limit))
                .items().stream()
                .map(DynamoDbTransactionHistoryRepository::toTransaction)
                .toList();
    }

    private static Map<String, AttributeValue> toItem(ScoredTransaction scored) {
        Transaction t = scored.transaction();
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("transactionId", string(t.transactionId()));
        item.put("accountId", string(t.accountId()));
        item.put("amount", number(t.amount()));
        item.put("currency", string(t.currency()));
        item.put("timestamp", string(SORTABLE_TIMESTAMP.format(t.timestamp())));
        if (t.merchantId() != null) {
            item.put("merchantId", string(t.merchantId()));
        }
        if (t.location() != null) {
            item.put("latitude", number(BigDecimal.valueOf(t.location().latitude())));
            item.put("longitude", number(BigDecimal.valueOf(t.location().longitude())));
        }
        item.put("status", string(scored.status().name()));
        item.put("riskScore", number(BigDecimal.valueOf(scored.riskScore())));
        item.put("triggeredRules", AttributeValue.fromL(scored.triggeredRules().stream()
                .map(DynamoDbTransactionHistoryRepository::toRuleMap)
                .toList()));
        return item;
    }

    private static AttributeValue toRuleMap(TriggeredRule rule) {
        return AttributeValue.fromM(Map.of("rule", string(rule.rule()), "reason", string(rule.reason())));
    }

    private static Transaction toTransaction(Map<String, AttributeValue> item) {
        GeoLocation location = item.containsKey("latitude")
                ? new GeoLocation(
                        Double.valueOf(item.get("latitude").n()), Double.valueOf(item.get("longitude").n()))
                : null;
        return new Transaction(
                item.get("transactionId").s(),
                item.get("accountId").s(),
                new BigDecimal(item.get("amount").n()),
                item.get("currency").s(),
                item.containsKey("merchantId") ? item.get("merchantId").s() : null,
                Instant.parse(item.get("timestamp").s()),
                location);
    }

    private static AttributeValue string(String value) {
        return AttributeValue.fromS(value);
    }

    private static AttributeValue number(BigDecimal value) {
        return AttributeValue.fromN(value.toPlainString());
    }
}
