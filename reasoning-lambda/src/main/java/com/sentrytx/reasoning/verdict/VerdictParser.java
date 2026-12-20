package com.sentrytx.reasoning.verdict;

import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the model's text into a {@link Verdict}, or refuses. A model can return anything, so
 * nothing is guessed or defaulted: a wrong default here could clear a fraud.
 */
@Component
public class VerdictParser {

    static final int MAX_REASONING_LENGTH = 1000;

    private final JsonMapper jsonMapper;

    public VerdictParser(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public Verdict parse(String answer) {
        JsonNode json = readObject(answer);
        return new Verdict(decision(json), confidence(json), reasoning(json));
    }

    private JsonNode readObject(String answer) {
        if (answer == null || answer.isBlank()) {
            throw new UnusableAnswerException("the answer was empty");
        }
        // Models sometimes wrap JSON in a ```json fence or a sentence; take the object itself.
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new UnusableAnswerException("the answer had no JSON object");
        }
        try {
            return jsonMapper.readTree(answer.substring(start, end + 1));
        } catch (JacksonException e) {
            throw new UnusableAnswerException("the answer was not valid JSON");
        }
    }

    private static Verdict.Decision decision(JsonNode json) {
        JsonNode value = json.path("verdict");
        return switch (value.isString() ? value.stringValue() : "") {
            case "flag" -> Verdict.Decision.FLAG;
            case "clear" -> Verdict.Decision.CLEAR;
            default -> throw new UnusableAnswerException("\"verdict\" must be \"flag\" or \"clear\"");
        };
    }

    private static double confidence(JsonNode json) {
        JsonNode value = json.path("confidence");
        if (!value.isNumber() || value.doubleValue() < 0 || value.doubleValue() > 1) {
            throw new UnusableAnswerException("\"confidence\" must be a number from 0 to 1");
        }
        return value.doubleValue();
    }

    private static String reasoning(JsonNode json) {
        JsonNode value = json.path("reasoning");
        if (!value.isString() || value.stringValue().isBlank()) {
            throw new UnusableAnswerException("\"reasoning\" must be a non-empty string");
        }
        String text = value.stringValue().strip();
        return text.length() <= MAX_REASONING_LENGTH ? text : text.substring(0, MAX_REASONING_LENGTH);
    }
}
