package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A number was given; {@code value} holds it.
 */
public record NumericAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp,
        BigDecimal value) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public NumericAnswerReceived {
        validationFailures = Defaults.list(validationFailures);
        value = Defaults.or(value, BigDecimal.ZERO);
    }
}
