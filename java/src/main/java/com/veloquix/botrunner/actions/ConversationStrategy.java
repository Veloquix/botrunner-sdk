package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** How two bridged connections talk to each other. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class ConversationStrategy permits TransferStrategy, TranslationStrategy {
    /** Creates the strategy. */
    ConversationStrategy() {
    }
}
