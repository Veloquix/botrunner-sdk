package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * BotRunner hit a failure and the conversation is about to end. Reply with a goodbye to have it
 * played first; reply with nothing and the caller hears a stock apology.
 */
public record SystemFailure(
        String type,
        UUID connectionId,
        ChannelType channel,
        String message) implements BotEvent {
}
