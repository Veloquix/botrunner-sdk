package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * A call the bot placed did not connect. The original caller is still with the bot.
 */
public record ConnectionMissed(
        String type,
        UUID connectionId,
        ChannelType channel,
        MissedReason reason) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public ConnectionMissed {
        reason = Defaults.or(reason, MissedReason.UNKNOWN);
    }
}
