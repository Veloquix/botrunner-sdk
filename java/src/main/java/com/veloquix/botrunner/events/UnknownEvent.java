package com.veloquix.botrunner.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * An event this version of the SDK does not know. Upgrade the SDK to handle it by type. {@code raw} is
 * the event exactly as BotRunner sent it.
 */
public record UnknownEvent(String type, UUID connectionId, ChannelType channel, JsonNode raw) implements BotEvent {
}
