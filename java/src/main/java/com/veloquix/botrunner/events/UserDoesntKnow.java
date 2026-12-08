package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The person said they do not know the answer.
 */
public record UserDoesntKnow(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public UserDoesntKnow {
        validationFailures = Defaults.list(validationFailures);
    }
}
