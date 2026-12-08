package com.veloquix.botrunner;

import java.util.UUID;

/** One party in the conversation: the person who reached the bot, or someone the bot dialed. */
public record Connection(UUID id, Channels channels) {
    /** Gives a connection without channels an empty set of them. */
    public Connection {
        channels = channels == null ? new Channels(null, null, null) : channels;
    }
}
