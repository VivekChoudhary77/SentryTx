package com.sentrytx.api.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.time.Duration;

/**
 * Builds the AWS clients. The only difference between LocalStack and real AWS is here.
 *
 * <p>With an endpoint configured, the clients use dummy credentials, so real keys on the
 * developer's machine are never sent to the emulator. Without one, the SDK's default chain
 * applies (on ECS, the task's IAM role).
 */
@Configuration(proxyBeanMethods = false)
public class AwsConfig {

    @Bean
    DynamoDbClient dynamoDbClient(AwsProperties properties) {
        return configure(DynamoDbClient.builder(), properties).build();
    }

    @Bean
    SqsClient sqsClient(AwsProperties properties) {
        return configure(SqsClient.builder(), properties).build();
    }

    private static <B extends AwsClientBuilder<B, ?>> B configure(B builder, AwsProperties properties) {
        builder.region(Region.of(properties.region()));
        // Callers are waiting on the HTTP request: fail in seconds rather than hang.
        builder.overrideConfiguration(c -> c
                .apiCallAttemptTimeout(Duration.ofSeconds(4))
                .apiCallTimeout(Duration.ofSeconds(10)));
        if (properties.endpoint() != null) {
            builder.endpointOverride(properties.endpoint());
            builder.credentialsProvider(
                    StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        return builder;
    }
}
