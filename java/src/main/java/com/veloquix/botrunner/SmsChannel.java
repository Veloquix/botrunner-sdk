package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.OffsetDateTime;

/** A text message thread on a connection. {@code outbound} is true when the bot started it. */
public record SmsChannel(
        String userNumber,
        String botNumber,
        @JsonProperty("isOutbound") boolean outbound,
        OffsetDateTime channelStarted,
        OffsetDateTime channelEnded) {
}
