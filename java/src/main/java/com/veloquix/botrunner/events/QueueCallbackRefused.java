package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * The callback was not scheduled; the caller is still holding.
 */
public record QueueCallbackRefused(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        QueueCallbackRefusal reason,
        String detail) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public QueueCallbackRefused {
        reason = Defaults.or(reason, QueueCallbackRefusal.UNKNOWN);
    }
}
