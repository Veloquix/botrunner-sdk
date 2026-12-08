package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * No audio was heard in the first seconds of the call; possibly an autodialer.
 */
public record NoAudioDetected(
        String type,
        UUID connectionId,
        ChannelType channel) implements BotEvent {
}
