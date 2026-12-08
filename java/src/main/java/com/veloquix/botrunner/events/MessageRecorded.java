package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * A voicemail finished recording while the caller was still on the line. {@code transcript} is what
 * was said, as best it could be read; it may be empty.
 */
public record MessageRecorded(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID voicemailId,
        int seconds,
        String transcript) implements BotEvent {
}
