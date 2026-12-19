#!/bin/bash
# Creates the DynamoDB table and SQS queues. LocalStack keeps nothing across restarts,
# so this runs on every start. The integration tests run this same script.
set -euo pipefail

TABLE=sentrytx-transactions
QUEUE=sentrytx-escalations
DLQ=sentrytx-escalations-dlq

# Primary key: transactionId, to fetch or update one transaction.
# Index: accountId + timestamp, to fetch an account's recent transactions in time order.
awslocal dynamodb create-table \
  --table-name "$TABLE" \
  --billing-mode PAY_PER_REQUEST \
  --attribute-definitions \
      AttributeName=transactionId,AttributeType=S \
      AttributeName=accountId,AttributeType=S \
      AttributeName=timestamp,AttributeType=S \
  --key-schema AttributeName=transactionId,KeyType=HASH \
  --global-secondary-indexes '[{
      "IndexName": "account-timestamp-index",
      "KeySchema": [
        {"AttributeName": "accountId", "KeyType": "HASH"},
        {"AttributeName": "timestamp", "KeyType": "RANGE"}
      ],
      "Projection": {"ProjectionType": "ALL"}
    }]' > /dev/null

# Dead-letter queue first: the main queue refers to it. Keeps failures for 14 days.
DLQ_URL=$(awslocal sqs create-queue --queue-name "$DLQ" \
  --attributes MessageRetentionPeriod=1209600 --query QueueUrl --output text)
DLQ_ARN=$(awslocal sqs get-queue-attributes --queue-url "$DLQ_URL" \
  --attribute-names QueueArn --query Attributes.QueueArn --output text)

# A message received 3 times without being deleted moves to the dead-letter queue.
# VisibilityTimeout must comfortably exceed the Phase 4 consumer's processing time.
awslocal sqs create-queue --queue-name "$QUEUE" --attributes '{
    "VisibilityTimeout": "180",
    "RedrivePolicy": "{\"deadLetterTargetArn\":\"'"$DLQ_ARN"'\",\"maxReceiveCount\":\"3\"}"
  }' > /dev/null

echo "SentryTx resources ready: table $TABLE, queues $QUEUE and $DLQ"
