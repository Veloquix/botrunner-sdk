package com.veloquix.botrunner.events;

/**
 * Self-reported confidence; each member is "complete", "high", "medium", or "not".
 */
public record NlpConfidence(
        String intent,
        String entities,
        String answer) {
}
