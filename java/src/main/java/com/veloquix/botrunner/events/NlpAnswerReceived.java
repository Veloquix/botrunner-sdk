package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The answer as interpreted by natural-language understanding. {@code judgment} holds notes on how
 * the answer was read, {@code reply} the reply to the instructions you gave, {@code intent} one of
 * the intents you offered or "none", and {@code entities} the extracted values by entity name, with
 * nested values as JSON text.
 */
public record NlpAnswerReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String questionName,
        String rawText,
        List<ValidationFailure> validationFailures,
        @JsonProperty("usedDTMF") boolean usedKeypad,
        OffsetDateTime timestamp,
        String judgment,
        @JsonProperty("answer") String reply,
        String intent,
        Map<String, String> entities,
        NlpConfidence confidence) implements Answer {
    /** Replaces members BotRunner left out with their empty values. */
    public NlpAnswerReceived {
        validationFailures = Defaults.list(validationFailures);
        entities = Defaults.map(entities);
    }
}
