package com.sentrytx.reasoning.bedrock;

import com.sentrytx.reasoning.prompt.FraudPrompt;
import com.sentrytx.reasoning.verdict.UnusableAnswerException;
import com.sentrytx.reasoning.verdict.Verdict;
import com.sentrytx.reasoning.verdict.VerdictParser;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static com.sentrytx.reasoning.support.Fixtures.FLAG;
import static com.sentrytx.reasoning.support.Fixtures.escalated;
import static com.sentrytx.reasoning.support.Fixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VerdictClientTest {

    private final ChatModel model = mock(ChatModel.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final VerdictClient client = new VerdictClient(model, new FraudPrompt(jsonMapper),
            new VerdictParser(jsonMapper),
            CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                    .slidingWindowSize(4).minimumNumberOfCalls(2).build()),
            properties());

    @Test
    void asksOnceWhenTheAnswerIsValid() {
        when(model.call(any(Prompt.class))).thenReturn(answer(FLAG));

        assertThat(ask().decision()).isEqualTo(Verdict.Decision.FLAG);
        verify(model, times(1)).call(any(Prompt.class));
    }

    @Test
    void asksAgainSayingWhatWasWrong() {
        when(model.call(any(Prompt.class))).thenReturn(answer("Looks fine to me"), answer(FLAG));

        assertThat(ask().decision()).isEqualTo(Verdict.Decision.FLAG);

        ArgumentCaptor<Prompt> prompts = ArgumentCaptor.forClass(Prompt.class);
        verify(model, times(2)).call(prompts.capture());
        assertThat(prompts.getAllValues().get(1).getSystemMessage().getText()).contains("had no JSON object");
    }

    @Test
    void givesUpAfterTheMaximumNumberOfAnswers() {
        when(model.call(any(Prompt.class))).thenReturn(answer("no"));

        assertThatThrownBy(this::ask).isInstanceOf(UnusableAnswerException.class);
        verify(model, times(2)).call(any(Prompt.class));
    }

    @Test
    void stopsCallingAfterRepeatedFailures() {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("Bedrock is down"));

        assertThatThrownBy(this::ask).hasMessage("Bedrock is down");
        assertThatThrownBy(this::ask).hasMessage("Bedrock is down");
        assertThatThrownBy(this::ask).isInstanceOf(CallNotPermittedException.class);
        verify(model, times(2)).call(any(Prompt.class));
    }

    private Verdict ask() {
        return client.ask(escalated("t-1", "shop"), List.of());
    }

    private static ChatResponse answer(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }
}
