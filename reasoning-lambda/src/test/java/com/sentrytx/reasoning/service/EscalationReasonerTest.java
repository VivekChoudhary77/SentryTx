package com.sentrytx.reasoning.service;

import com.sentrytx.reasoning.bedrock.VerdictClient;
import com.sentrytx.reasoning.repository.TransactionRepository;
import com.sentrytx.reasoning.repository.TransactionRepository.State;
import com.sentrytx.reasoning.verdict.UnusableAnswerException;
import com.sentrytx.reasoning.verdict.Verdict;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.ZoneOffset;

import static com.sentrytx.reasoning.support.Fixtures.NOW;
import static com.sentrytx.reasoning.support.Fixtures.escalated;
import static com.sentrytx.reasoning.support.Fixtures.properties;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EscalationReasonerTest {

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final VerdictClient client = mock(VerdictClient.class);
    private final EscalationReasoner reasoner = new EscalationReasoner(
            repository, client, Clock.fixed(NOW, ZoneOffset.UTC), properties(), "test-model");

    @Test
    void storesTheVerdict() {
        Verdict verdict = new Verdict(Verdict.Decision.FLAG, 0.9, "Unusual.");
        when(repository.stateOf("t-1")).thenReturn(State.AWAITING_VERDICT);
        when(client.ask(any(), any())).thenReturn(verdict);

        reasoner.process(escalated("t-1", "shop"));

        verify(repository).saveVerdict("t-1", verdict, "test-model", NOW);
    }

    @Test
    void duplicateMessageDoesNotPayForAnotherAnswer() {
        when(repository.stateOf("t-1")).thenReturn(State.DONE);

        reasoner.process(escalated("t-1", "shop"));

        verifyNoInteractions(client);
    }

    @Test
    void unknownTransactionFails() {
        when(repository.stateOf("t-1")).thenReturn(State.MISSING);

        assertThatThrownBy(() -> reasoner.process(escalated("t-1", "shop"))).hasMessageContaining("t-1");
        verifyNoInteractions(client);
    }

    @Test
    void nothingIsStoredWhenThereIsNoUsableAnswer() {
        when(repository.stateOf("t-1")).thenReturn(State.AWAITING_VERDICT);
        when(client.ask(any(), any())).thenThrow(new UnusableAnswerException("no usable answer"));

        assertThatThrownBy(() -> reasoner.process(escalated("t-1", "shop")))
                .isInstanceOf(UnusableAnswerException.class);
        verify(repository, never()).saveVerdict(any(), any(), any(), any());
    }
}
