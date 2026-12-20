package com.sentrytx.reasoning.support;

import com.sentrytx.reasoning.config.ReasoningProperties;
import com.sentrytx.reasoning.model.EscalatedTransaction;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public final class Fixtures {

    public static final Instant NOW = Instant.parse("2026-12-19T12:00:00Z");
    public static final String FLAG = """
            {"verdict":"flag","confidence":0.9,"reasoning":"Unlike past spending."}""";

    private Fixtures() {
    }

    public static EscalatedTransaction escalated(String id, String merchant) {
        return new EscalatedTransaction(
                new EscalatedTransaction.Transaction(
                        id, "acc-1", new BigDecimal("9000"), "USD", merchant, NOW, null),
                50,
                List.of(new EscalatedTransaction.TriggeredRule("AMOUNT_OUTLIER", "amount 9000 exceeds 5000")));
    }

    public static ReasoningProperties properties() {
        return new ReasoningProperties(20, 2,
                new ReasoningProperties.CircuitBreaker(4, 2, 50, Duration.ofMinutes(1)));
    }
}
