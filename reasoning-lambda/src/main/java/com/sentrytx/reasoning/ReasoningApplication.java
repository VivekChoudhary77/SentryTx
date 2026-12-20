package com.sentrytx.reasoning;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point for local runs. On AWS, Lambda starts at {@code EscalationHandler} instead. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ReasoningApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReasoningApplication.class, args);
    }
}
