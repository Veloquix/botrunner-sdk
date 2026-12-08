package com.veloquix.botrunner;

/**
 * Your bot. BotRunner calls it every time something happens in a conversation; look at
 * {@link Conversation#event()}, queue what should happen next on the conversation, and return.
 */
@FunctionalInterface
public interface BotHandler {
    /** Handles one turn of a conversation. */
    void handle(Conversation conversation) throws Exception;
}
