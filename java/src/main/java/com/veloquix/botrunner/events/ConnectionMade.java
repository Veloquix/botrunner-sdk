package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * A second party the bot dialed has answered. Bridge them with a Connect action.
 */
public record ConnectionMade(
        String type,
        UUID connectionId,
        ChannelType channel,
        Answerer answerer) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public ConnectionMade {
        answerer = Defaults.or(answerer, Answerer.UNKNOWN);
    }
}
