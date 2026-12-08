package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.CloseStrategy;

/** Bridges the conversation's two connections so the people on them can talk. */
@JsonTypeName("Connect")
public final class Connect extends BotAction {
    @JsonProperty("conversationStrategy")
    private ConversationStrategy strategy = new TransferStrategy();

    @JsonProperty("strategy")
    private CloseStrategy onHangup = CloseStrategy.END_ON_HANGUP;

    /** Creates the connect from its name. */
    public Connect(String name) {
        super(name);
    }

    /**
     * Returns how the two talk: a plain transfer by default, or a {@link TranslationStrategy} for live
     * translation.
     */
    public ConversationStrategy strategy() {
        return strategy;
    }

    /**
     * Sets how the two talk: a plain transfer by default, or a {@link TranslationStrategy} for live
     * translation.
     */
    public Connect strategy(ConversationStrategy value) {
        this.strategy = value;
        return this;
    }

    /** Returns what happens when one side hangs up. */
    public CloseStrategy onHangup() {
        return onHangup;
    }

    /** Sets what happens when one side hangs up. */
    public Connect onHangup(CloseStrategy value) {
        this.onHangup = value;
        return this;
    }
}
