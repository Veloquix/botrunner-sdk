package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * A text message arrived that is not the answer to an open question.
 */
public record SMSReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String text) implements BotEvent {
}
