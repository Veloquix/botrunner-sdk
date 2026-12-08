package com.veloquix.botrunner;

import com.veloquix.botrunner.internal.Defaults;
import java.util.List;

/**
 * What is known about the person from earlier conversations. Only present when the application
 * remembers conversations. {@code customer} is the customer on file, or null when the contact is new;
 * {@code conversations} holds their most recent remembered conversations, newest first.
 */
public record CustomerHistory(KnownCustomer customer, List<PastConversation> conversations) {
    /** Replaces a missing list of conversations with an empty one. */
    public CustomerHistory {
        conversations = Defaults.list(conversations);
    }
}
