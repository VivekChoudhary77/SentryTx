package com.sentrytx.reasoning.verdict;

/** The model replied, but not with a valid verdict. The message says what was wrong. */
public class UnusableAnswerException extends RuntimeException {

    public UnusableAnswerException(String message) {
        super(message);
    }
}
