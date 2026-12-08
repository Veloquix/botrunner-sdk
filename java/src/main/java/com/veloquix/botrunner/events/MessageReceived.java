package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * The person wrote on a channel the bot was not asking anything on. The channel is now part of the
 * conversation, so the bot can reply there.
 */
public record MessageReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        String text) implements BotEvent {
}
