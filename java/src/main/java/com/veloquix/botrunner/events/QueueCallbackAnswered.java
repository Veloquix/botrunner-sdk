package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The person answered their callback and the conversation is live again. An agent is being found;
 * {@link QueueConnected} or {@link QueueLeft} follows. {@code attempt} says which callback attempt
 * reached them, starting at 1.
 */
public record QueueCallbackAnswered(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        UUID entryId,
        int attempt) implements BotEvent {
}
