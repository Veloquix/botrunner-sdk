package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * A live phone call has nothing left to do. Reply with actions and the call continues; reply with
 * none and BotRunner apologizes to the caller and hangs up.
 */
public record Stalled(
        String type,
        UUID connectionId,
        ChannelType channel,
        int idleForSeconds,
        int maxIdleSeconds) implements BotEvent {
}
