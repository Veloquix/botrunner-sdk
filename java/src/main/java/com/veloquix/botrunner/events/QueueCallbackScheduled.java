package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The person will be called back and keeps their place in line. Unless {@code offeredByBotRunner}
 * is set, say goodbye and end the call; when it is set, BotRunner made the offer itself and is
 * already saying goodbye, so send no actions. {@code number} is the number that will be rung.
 */
public record QueueCallbackScheduled(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        UUID entryId,
        String number,
        int position,
        int estimatedWaitSeconds,
        boolean offeredByBotRunner) implements BotEvent {
}
