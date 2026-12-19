package com.sentrytx.api.queue;

import com.sentrytx.api.model.ScoredTransaction;

/**
 * Hands a suspicious transaction over to the asynchronous AI reasoning step.
 */
public interface EscalationPublisher {

    void publish(ScoredTransaction escalated);
}
