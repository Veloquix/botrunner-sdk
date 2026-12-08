package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * The wait ended without an agent. The caller is still on the line.
 */
public record QueueLeft(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID queueId,
        QueueLeftReason reason,
        String detail) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public QueueLeft {
        reason = Defaults.or(reason, QueueLeftReason.UNKNOWN);
    }
}
