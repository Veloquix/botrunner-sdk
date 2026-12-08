package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * Where the caller stands in the queue now.
 */
public record QueueUpdate(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        int position,
        int estimatedWaitSeconds,
        boolean noAgents,
        boolean callbackOffered) implements BotEvent {
}
