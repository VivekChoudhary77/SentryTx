package com.sentrytx.reasoning.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class ReasoningConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    DynamoDbClient dynamoDbClient(AwsProperties properties) {
        return configure(DynamoDbClient.builder()
                .overrideConfiguration(c -> c.apiCallTimeout(Duration.ofSeconds(10))), properties).build();
    }

    @Bean
    @Profile("local")
    SqsClient sqsClient(AwsProperties properties) {
        return configure(SqsClient.builder(), properties).build();
    }

    /**
     * Stops calling Bedrock for a while once most recent calls have failed, so an outage does
     * not leave every message waiting for a timeout. The messages return to the queue.
     */
    @Bean
    CircuitBreaker bedrockCircuitBreaker(ReasoningProperties properties) {
        ReasoningProperties.CircuitBreaker settings = properties.circuitBreaker();
        return CircuitBreaker.of("bedrock", CircuitBreakerConfig.custom()
                .slidingWindowSize(settings.window())
                .minimumNumberOfCalls(settings.minCalls())
                .failureRateThreshold(settings.failureRatePercent())
                .waitDurationInOpenState(settings.openFor())
                .permittedNumberOfCallsInHalfOpenState(1)
                .build());
    }

    /** With an endpoint set, dummy credentials keep real keys away from the emulator. */
    private static <B extends AwsClientBuilder<B, ?>> B configure(B builder, AwsProperties properties) {
        builder.region(Region.of(properties.region()));
        if (properties.endpoint() != null) {
            builder.endpointOverride(properties.endpoint());
            builder.credentialsProvider(
                    StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
        }
        return builder;
    }
}
