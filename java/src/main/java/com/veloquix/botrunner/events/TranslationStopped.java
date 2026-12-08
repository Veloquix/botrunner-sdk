package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * Live translation stopped for the person on this connection. Both people still hear each other's
 * own voice.
 */
public record TranslationStopped(
        String type,
        UUID connectionId,
        ChannelType channel,
        String reason) implements BotEvent {
}
