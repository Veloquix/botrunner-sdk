package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.UUID;

/**
 * How a ConnectCall went. It is the only event the request produces, and it arrives once BotRunner has
 * nothing left to do for it. The connection id is the connection of whoever answered when the outcome
 * is {@link ConnectCallOutcome#CONNECTED}, and null otherwise.
 */
public record ConnectCallFinished(
        String type,
        UUID connectionId,
        ChannelType channel,
        ConnectCallOutcome outcome) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public ConnectCallFinished {
        outcome = Defaults.or(outcome, ConnectCallOutcome.UNKNOWN);
    }
}
