package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A yes or a no was given; {@code value} is true for yes.
 */
public record YesNoAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp,
        boolean value) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public YesNoAnswerReceived {
        validationFailures = Defaults.list(validationFailures);
    }
}
