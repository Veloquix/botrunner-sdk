package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * One side of the conversation hung up while the conversation was kept alive.
 */
public record ConnectionClosed(
        String type,
        UUID connectionId,
        ChannelType channel) implements BotEvent {
}
