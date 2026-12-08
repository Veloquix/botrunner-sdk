package com.veloquix.botrunner;

import com.veloquix.botrunner.internal.Defaults;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * An earlier conversation with the same person. {@code applicationId} says which of the account's bots
 * ran it, {@code summary} is a summary of what was said, with sensitive values left out, and
 * {@code clientDetails} holds the notes your bot stored as the customer history details that time.
 */
public record PastConversation(
        UUID conversationId,
        UUID applicationId,
        List<String> channels,
        OffsetDateTime started,
        OffsetDateTime ended,
        String summary,
        String clientDetails) {
    /** Replaces a missing list of channels with an empty one. */
    public PastConversation {
        channels = Defaults.list(channels);
    }
}
