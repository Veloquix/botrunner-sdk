package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * One utterance relayed through live translation; sent only when you asked for them.
 */
public record UtteranceTranslated(
        String type,
        UUID connectionId,
        ChannelType channel,
        String sourceLanguage,
        String targetLanguage,
        String text,
        String translation) implements BotEvent {
}
