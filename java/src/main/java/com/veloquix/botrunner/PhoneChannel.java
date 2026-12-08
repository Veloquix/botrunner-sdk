package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

/** A phone call on a connection. {@code outbound} is true when the bot placed the call. */
public record PhoneChannel(
        String userNumber,
        String botNumber,
        @JsonProperty("isOutbound") boolean outbound,
        boolean mayBeJunk,
        OffsetDateTime channelStarted,
        OffsetDateTime channelEnded) {
}
