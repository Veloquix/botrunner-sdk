package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * A call the bot placed to the user was answered; the phone channel is live.
 */
public record OutboundCallStarted(
        String type,
        UUID connectionId,
        ChannelType channel,
        Answerer answerer) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public OutboundCallStarted {
        answerer = Defaults.or(answerer, Answerer.UNKNOWN);
    }
}
