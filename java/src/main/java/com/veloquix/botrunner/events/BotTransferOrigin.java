package com.veloquix.botrunner.events;

import java.util.UUID;

/**
 * Where a transferred caller came from; {@code reason} is the handing-off bot's reason, in its
 * words.
 */
public record BotTransferOrigin(
        UUID applicationId,
        UUID conversationId,
        String reason,
        String callerName) {
}
