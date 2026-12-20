package com.sentrytx.reasoning.handler;

import com.amazonaws.services.lambda.runtime.events.SQSBatchResponse.BatchItemFailure;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import com.sentrytx.reasoning.service.EscalationReasoner;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static com.sentrytx.reasoning.support.Fixtures.escalated;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EscalationHandlerTest {

    private final EscalationReasoner reasoner = mock(EscalationReasoner.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final EscalationHandler handler = new EscalationHandler(reasoner, jsonMapper);

    @Test
    void reportsOnlyTheMessagesThatFailed() {
        doThrow(new IllegalStateException("boom")).when(reasoner).process(escalated("bad", "shop"));
        SQSEvent event = new SQSEvent();
        event.setRecords(List.of(
                message("m1", jsonMapper.writeValueAsString(escalated("bad", "shop"))),
                message("m2", "not json"),
                message("m3", jsonMapper.writeValueAsString(escalated("good", "shop")))));

        var response = handler.handleRequest(event, null);

        assertThat(response.getBatchItemFailures())
                .extracting(BatchItemFailure::getItemIdentifier).containsExactly("m1", "m2");
        verify(reasoner).process(escalated("good", "shop"));
    }

    private static SQSEvent.SQSMessage message(String id, String body) {
        SQSEvent.SQSMessage message = new SQSEvent.SQSMessage();
        message.setMessageId(id);
        message.setBody(body);
        return message;
    }
}
