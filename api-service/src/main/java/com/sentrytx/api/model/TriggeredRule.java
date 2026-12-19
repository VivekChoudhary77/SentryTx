package com.sentrytx.api.model;

/**
 * A rule that tripped, as shown to API callers: which rule, and what it measured.
 */
public record TriggeredRule(String rule, String reason) {
}
