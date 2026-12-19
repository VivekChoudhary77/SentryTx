package com.sentrytx.api.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * Where the AWS resources are, bound from {@code sentrytx.aws.*}.
 *
 * @param endpoint LocalStack's address; left unset on real AWS, where the SDK works out
 *                 the address from the region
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
