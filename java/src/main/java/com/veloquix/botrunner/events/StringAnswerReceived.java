package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Free text was given; {@code value} holds it.
 */
public record StringAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp,
        String value) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public StringAnswerReceived {
        validationFailures = Defaults.list(validationFailures);
    }
}
