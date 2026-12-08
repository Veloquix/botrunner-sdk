package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The question got no usable answer; {@code reason} says why.
 */
public record InvalidAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        @JsonProperty("invalidType") InvalidReason reason,
        OffsetDateTime timestamp) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public InvalidAnswerReceived {
        reason = Defaults.or(reason, InvalidReason.UNKNOWN);
    }
}
