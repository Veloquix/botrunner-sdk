package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A menu option was chosen, by key or by saying one of its keywords; {@code key} is the option's
 * key.
 */
public record DtmfAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp,
        String key) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public DtmfAnswerReceived {
        validationFailures = Defaults.list(validationFailures);
    }
}
