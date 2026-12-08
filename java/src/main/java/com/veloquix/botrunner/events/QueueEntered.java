package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The caller is waiting in the queue. Start the hold audio. {@code position} is the place in line,
 * starting at 1; {@code estimatedWaitSeconds} is rounded up to the minute, and 1200 means "more
 * than 20 minutes"; {@code noAgents} is true when nobody who serves the queue is on shift right
 * now; {@code callbackOffered} is true when the queue would rather call this person back, which you
 * offer with a RequestCallback action.
 */
public record QueueEntered(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        UUID entryId,
        int position,
        int estimatedWaitSeconds,
        boolean noAgents,
        boolean callbackOffered) implements BotEvent {
}
