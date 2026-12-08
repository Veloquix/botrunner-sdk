package com.veloquix.botrunner;

import java.time.OffsetDateTime;

/** A web chat on a connection. {@code origin} is the site the chat was opened from. */
public record ChatChannel(String origin, OffsetDateTime channelStarted, OffsetDateTime channelEnded) {
}
