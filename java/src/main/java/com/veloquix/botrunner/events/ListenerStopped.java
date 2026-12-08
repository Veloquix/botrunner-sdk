package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * A background listener stopped on its own.
 */
public record ListenerStopped(
        String type,
        UUID connectionId,
        ChannelType channel,
        String listenerName,
        String reason,
        boolean failed) implements BotEvent {
}
