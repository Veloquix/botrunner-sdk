package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * Everything you sent has finished and nothing is waiting on the person.
 */
public record Ready(
        String type,
        UUID connectionId,
        ChannelType channel) implements BotEvent {
}
