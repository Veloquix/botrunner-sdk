package com.veloquix.botrunner;

import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * One line of what has been said in the conversation. {@code action} is the name of the action that
 * produced the line, {@code parseInfo} how BotRunner interpreted the line, when it did, and
 * {@code chat} the LLM chat the line belongs to, if any.
 */
public record TranscriptLine(
        UUID connectionId,
        ChannelType channelType,
        String action,
        String languageCode,
        String text,
        String parseInfo,
        Speaker speaker,
        OffsetDateTime timestamp,
        String chat) {
    /** Replaces a channel or speaker BotRunner left out with the unknown value. */
    public TranscriptLine {
        channelType = Defaults.or(channelType, ChannelType.UNKNOWN);
        speaker = Defaults.or(speaker, Speaker.UNKNOWN);
    }
}
