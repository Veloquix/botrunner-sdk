package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The person went quiet for too long and BotRunner closed the conversation.
 */
public record ConversationAbandoned(
        String type,
        UUID connectionId,
        ChannelType channel,
        OffsetDateTime lastInteraction,
        int idleForSeconds) implements BotEvent {
}
