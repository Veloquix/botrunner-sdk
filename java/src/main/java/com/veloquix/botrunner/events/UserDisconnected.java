package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Web chat: the person's browser has been gone for a while. The conversation is still running;
 * reply with nothing to wait for them, or end it.
 */
public record UserDisconnected(
        String type,
        UUID connectionId,
        ChannelType channel,
        OffsetDateTime disconnectedAt,
        int disconnectedForSeconds) implements BotEvent {
}
