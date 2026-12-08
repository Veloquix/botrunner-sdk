package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The person asked for a moment before answering.
 */
public record UserNeedsTime(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public UserNeedsTime {
        validationFailures = Defaults.list(validationFailures);
    }
}
