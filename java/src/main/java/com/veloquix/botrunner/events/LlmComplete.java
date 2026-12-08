package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.TranscriptLine;
import com.veloquix.botrunner.internal.Defaults;
import java.util.List;
import java.util.UUID;

/**
 * An LLM chat or one-pass run finished; {@code outcome} says how.
 */
public record LlmComplete(
        String type,
        UUID connectionId,
        ChannelType channel,
        String chatName,
        LlmOutcome outcome,
        List<TranscriptLine> transcript) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public LlmComplete {
        transcript = Defaults.list(transcript);
    }
}
