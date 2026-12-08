package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The caller is on their way to another bot. Nothing more can be said on this call; a {@link
 * ConversationEnded} follows.
 */
public record TransferStarted(
        String type,
        UUID connectionId,
        ChannelType channel,
        UUID applicationId,
        boolean bridged) implements BotEvent {
}
