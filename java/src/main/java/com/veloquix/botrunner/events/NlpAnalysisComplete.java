package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.Map;
import java.util.UUID;

/**
 * The result of an NlpAnalysis action. Members you did not ask for are null. {@code name} is the
 * name of the analysis this answers, {@code reply} the reply to the instructions you gave, {@code
 * intent} one of the intents you offered or "none", {@code entities} the extracted values by entity
 * name with nested values as JSON text, and {@code error} is set when the analysis could not run.
 */
public record NlpAnalysisComplete(
        String type,
        UUID connectionId,
        ChannelType channel,
        String name,
        String judgment,
        @JsonProperty("answer") String reply,
        String intent,
        Map<String, String> entities,
        NlpConfidence confidence,
        String error) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public NlpAnalysisComplete {
        entities = Defaults.map(entities);
    }
}
