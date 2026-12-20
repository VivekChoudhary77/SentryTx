package com.sentrytx.reasoning.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * Where DynamoDB and SQS are, bound from {@code sentrytx.aws.*}. Bedrock is configured
 * separately under {@code spring.ai.bedrock.*}.
 *
 * @param endpoint LocalStack's address; left unset on real AWS
 */
@Validated
@ConfigurationProperties(prefix = "sentrytx.aws")
public record AwsProperties(
        @NotBlank String region,
        URI endpoint,
        @NotBlank String transactionsTable,
        @NotBlank String escalationQueue
) {
}
