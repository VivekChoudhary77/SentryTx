package com.sentrytx.api.controller;

import com.sentrytx.api.model.Transaction;
import com.sentrytx.api.model.TransactionResponse;
import com.sentrytx.api.model.TransactionStatus;
import com.sentrytx.api.model.TriggeredRule;
import com.sentrytx.api.service.TransactionIngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import software.amazon.awssdk.core.exception.SdkClientException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Slice test: loads only the MVC layer (controller, converters, validation, advice)
 * with the service mocked out, so it starts in a fraction of the time a full context takes
 * and fails only for HTTP-layer reasons.
 */
@WebMvcTest(TransactionController.class)
class TransactionControllerTest {

    private static final String ENDPOINT = "/api/v1/transactions";

    @Autowired
    private MockMvcTester mockMvc;

    @MockitoBean
    private TransactionIngestionService ingestionService;

    @Test
    void acceptsValidTransaction() {
        Instant receivedAt = Instant.parse("2026-09-18T10:15:30Z");
        given(ingestionService.ingest(any(Transaction.class))).willReturn(
                new TransactionResponse("txn-001", TransactionStatus.ESCALATED, receivedAt, 60,
                        List.of(new TriggeredRule("GEO_JUMP", "5570 km in 30 min"))));

        String payload = """
                {
                  "accountId": "acc-123",
                  "amount": 42.50,
                  "currency": "USD",
                  "merchantId": "m-9",
                  "location": { "latitude": 40.71, "longitude": -74.00 }
                }
                """;

        assertThat(mockMvc.post().uri(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .hasPathSatisfying("$.transactionId",
                        value -> assertThat(value).asString().isEqualTo("txn-001"))
                .hasPathSatisfying("$.status",
                        value -> assertThat(value).asString().isEqualTo("ESCALATED"))
                .hasPathSatisfying("$.receivedAt",
                        value -> assertThat(value).asString().isNotBlank())
                .hasPathSatisfying("$.riskScore",
                        value -> assertThat(value).asNumber().isEqualTo(60))
                .hasPathSatisfying("$.triggeredRules[0].rule",
                        value -> assertThat(value).asString().isEqualTo("GEO_JUMP"));
    }

    @Test
    void rejectsPayloadWithMissingAccountAndNegativeAmount() {
        String payload = """
                {
                  "amount": -5,
                  "currency": "USD"
                }
                """;

        assertThat(mockMvc.post().uri(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.errors.accountId",
                        value -> assertThat(value).asString().isEqualTo("accountId is required"))
                .hasPathSatisfying("$.errors.amount",
                        value -> assertThat(value).asString().isEqualTo("amount must be greater than zero"));

        verifyNoInteractions(ingestionService);
    }

    @Test
    void rejectsMalformedJson() {
        assertThat(mockMvc.post().uri(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"accountId\": "))
                .hasStatus(HttpStatus.BAD_REQUEST);

        verifyNoInteractions(ingestionService);
    }

    @Test
    void awsFailureBecomes503Problem() {
        given(ingestionService.ingest(any(Transaction.class)))
                .willThrow(SdkClientException.create("connection refused: internal-host"));

        assertThat(mockMvc.post().uri(ENDPOINT)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "accountId": "acc-123", "amount": 5, "currency": "USD" }
                        """))
                .hasStatus(HttpStatus.SERVICE_UNAVAILABLE)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText().contains("Retry").doesNotContain("internal-host");
    }
}
