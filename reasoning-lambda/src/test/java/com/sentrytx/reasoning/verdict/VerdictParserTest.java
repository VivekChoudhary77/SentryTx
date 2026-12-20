package com.sentrytx.reasoning.verdict;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VerdictParserTest {

    private final VerdictParser parser = new VerdictParser(JsonMapper.builder().build());

    @Test
    void readsAValidAnswer() {
        assertThat(parser.parse("""
                {"verdict":"clear","confidence":0.8,"reasoning":"Rent, paid monthly."}"""))
                .isEqualTo(new Verdict(Verdict.Decision.CLEAR, 0.8, "Rent, paid monthly."));
    }

    @Test
    void acceptsJsonInsideAMarkdownFence() {
        assertThat(parser.parse("""
                ```json
                {"verdict":"flag","confidence":1,"reasoning":"Impossible travel."}
                ```""").decision()).isEqualTo(Verdict.Decision.FLAG);
    }

    @Test
    void shortensVeryLongReasoning() {
        String answer = "{\"verdict\":\"flag\",\"confidence\":1,\"reasoning\":\"" + "x".repeat(5000) + "\"}";
        assertThat(parser.parse(answer).reasoning()).hasSize(VerdictParser.MAX_REASONING_LENGTH);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "I think it is fine", "{\"verdict\":\"clear\"", "{verdict: clear}", "} {"})
    void refusesAnythingThatIsNotAJsonObject(String answer) {
        assertThatThrownBy(() -> parser.parse(answer)).isInstanceOf(UnusableAnswerException.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '\0', value = {
            "{\"confidence\":1,\"reasoning\":\"r\"}                           | verdict",
            "{\"verdict\":\"maybe\",\"confidence\":1,\"reasoning\":\"r\"}     | verdict",
            "{\"verdict\":\"clear\",\"reasoning\":\"r\"}                      | confidence",
            "{\"verdict\":\"clear\",\"confidence\":95,\"reasoning\":\"r\"}    | confidence",
            "{\"verdict\":\"clear\",\"confidence\":\"high\",\"reasoning\":\"r\"} | confidence",
            "{\"verdict\":\"clear\",\"confidence\":1,\"reasoning\":\" \"}     | reasoning",
    })
    void refusesMissingOrInvalidFields(String answer, String field) {
        assertThatThrownBy(() -> parser.parse(answer))
                .isInstanceOf(UnusableAnswerException.class)
                .hasMessageContaining(field);
    }
}
