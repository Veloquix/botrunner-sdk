package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * One channel of the conversation closed; others may still be open.
 */
public record ChannelClosed(
        String type,
        UUID connectionId,
        ChannelType channel) implements BotEvent {
}
