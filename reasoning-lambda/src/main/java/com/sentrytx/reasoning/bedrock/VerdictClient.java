package com.sentrytx.reasoning.bedrock;

import com.sentrytx.reasoning.config.ReasoningProperties;
import com.sentrytx.reasoning.model.EscalatedTransaction;
import com.sentrytx.reasoning.model.PastTransaction;
import com.sentrytx.reasoning.prompt.FraudPrompt;
import com.sentrytx.reasoning.verdict.UnusableAnswerException;
import com.sentrytx.reasoning.verdict.Verdict;
import com.sentrytx.reasoning.verdict.VerdictParser;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Asks the model for a verdict. Two kinds of failure are handled in different places:
 * <ul>
 *   <li>The call fails (throttling, timeout): the AWS SDK already retries, so this class does
 *       not. Retrying here as well would multiply the attempts.</li>
 *   <li>The call works but the answer is unusable: asked again here, saying what was wrong.</li>
 * </ul>
 */
@Component
public class VerdictClient {

    private static final Logger log = LoggerFactory.getLogger(VerdictClient.class);

    private final ChatModel chatModel;
    private final FraudPrompt fraudPrompt;
    private final VerdictParser parser;
    private final CircuitBreaker circuitBreaker;
    private final int maxAttempts;

    public VerdictClient(ChatModel chatModel, FraudPrompt fraudPrompt, VerdictParser parser,
                         CircuitBreaker circuitBreaker, ReasoningProperties properties) {
        this.chatModel = chatModel;
        this.fraudPrompt = fraudPrompt;
        this.parser = parser;
        this.circuitBreaker = circuitBreaker;
        this.maxAttempts = properties.maxAttempts();
    }

    public Verdict ask(EscalatedTransaction escalated, List<PastTransaction> history) {
        String problem = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Prompt prompt = fraudPrompt.build(escalated, history, problem);
            ChatResponse response = circuitBreaker.executeSupplier(() -> chatModel.call(prompt));
            try {
                return parser.parse(textOf(response));
            } catch (UnusableAnswerException e) {
                problem = e.getMessage();
                log.warn("Unusable model answer (attempt {} of {}): {}", attempt, maxAttempts, problem);
            }
        }
        throw new UnusableAnswerException("no usable answer after " + maxAttempts + " attempts: " + problem);
    }

    private static String textOf(ChatResponse response) {
        return response == null || response.getResult() == null
                ? null : response.getResult().getOutput().getText();
    }
}
