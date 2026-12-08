package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The two connections are now bridged and can hear each other.
 */
public record ConnectionsJoined(
        String type,
        UUID connectionId,
        ChannelType channel) implements BotEvent {
}
