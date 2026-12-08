package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** The two people hear each other directly. */
@JsonTypeName("TransferConversationStrategy")
public final class TransferStrategy extends ConversationStrategy {
    /** Creates the transfer strategy with its default settings. */
    public TransferStrategy() {
    }
}
