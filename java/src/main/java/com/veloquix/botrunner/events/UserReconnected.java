package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Web chat: the person came back after a {@link UserDisconnected}.
 */
public record UserReconnected(
        String type,
        UUID connectionId,
        ChannelType channel,
        OffsetDateTime disconnectedAt,
        OffsetDateTime reconnectedAt,
        int disconnectedForSeconds) implements BotEvent {
}
