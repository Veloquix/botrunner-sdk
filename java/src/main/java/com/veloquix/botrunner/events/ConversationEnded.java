package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * The conversation was brought to a close. Nothing more can be sent. {@code byUser} is true when
 * the person ended it (hung up, closed the chat); {@code parkedUntil} is set when the conversation
 * is parked, and until that time the same person can resume it; {@code transferredTo} is set when
 * it ended because the caller was handed to that other bot.
 */
public record ConversationEnded(
        String type,
        UUID connectionId,
        ChannelType channel,
        boolean byUser,
        OffsetDateTime parkedUntil,
        UUID transferredTo) implements BotEvent {
}
