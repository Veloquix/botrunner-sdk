package com.veloquix.botrunner;

/**
 * A dial that is under way. Nothing has been answered yet: your handler hears {@code OutboundCallStarted}
 * or {@code ConnectionMissed} next, under this conversation. {@code connectionId} is the connection the
 * phone call belongs to once it is answered.
 */
public record StartedCall(String conversationId, String connectionId) {
}
