package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * A parked conversation is live again: the same person got back in touch. Variables, tags and the
 * transcript are intact. Nothing is asked yet, so respond as you would to a new call or message.
 * {@code text} is what they sent; empty for a call.
 */
public record ConversationResumed(
        String type,
        UUID connectionId,
        ChannelType channel,
        String text,
        OffsetDateTime endedAt,
        int parkedForSeconds) implements BotEvent {
}
