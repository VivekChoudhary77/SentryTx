# SentryTx

Real-time transaction fraud scoring. Transactions arrive over REST, cheap rule-based checks
run immediately, and anything suspicious is escalated to an LLM (AWS Bedrock via Spring AI)
for a reasoned verdict. Everything is stored and shown flowing through a live dashboard.

No ML model is trained anywhere. All AI capability comes from prompting a pretrained model.

## Stack

Java 21, Spring Boot 4.1.1, Spring AI 2.0.1, Maven. AWS services (SQS, DynamoDB, Lambda,
Bedrock) run on LocalStack during development.

## Modules

| Module | Purpose | Introduced |
| --- | --- | --- |
| `api-service` | REST ingest, rule scoring, DynamoDB writes, SQS publish | Phase 1 |
| `reasoning-lambda` | SQS-triggered Bedrock reasoning step | Phase 4 |

They stay separate Maven modules because they deploy to different places (ECS vs. Lambda).

## Build phases

1. **Project skeleton** — REST endpoint accepting a transaction payload. *(current)*
2. Rule-based scoring engine (amount outlier, velocity, geo-jump).
3. Local AWS wiring on LocalStack (SQS + DynamoDB).
4. AI reasoning step (Bedrock via Spring AI, structured verdict).
5. Real-time dashboard (CloudWatch + Grafana, React fallback).
6. End-to-end local test.

Terraform, CI/CD, and observability hardening come after Phase 6.

## Running Phase 1

```bash
mvn verify                          # build both modules, run tests
mvn -pl api-service spring-boot:run # start on http://localhost:8080
```

Submit a transaction:

```bash
curl -i -X POST localhost:8080/api/v1/transactions \
  -H 'Content-Type: application/json' \
  -d '{"accountId":"acc-123","amount":42.50,"currency":"USD","merchantId":"m-9",
       "location":{"latitude":40.71,"longitude":-74.00}}'
```

Returns `202 Accepted` with the assigned `transactionId` and status `RECEIVED`.
`transactionId` and `timestamp` are optional; the service fills them in when omitted.

Invalid payloads return `400` as `application/problem+json` with an `errors` object
naming every rejected field.
