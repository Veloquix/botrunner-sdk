package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * An agent answered and is talking to the caller.
 */
public record QueueConnected(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        UUID agentId) implements BotEvent {
}
