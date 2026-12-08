package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.internal.WellKnown;
import java.util.UUID;

/** An action aimed at one connection. Leave the connection id unset for the primary connection. */
public abstract sealed class ConnectionAction<T extends ConnectionAction<T>> extends BotAction
        permits Talk, PlayAudio, SendDtmf, ClearAudio, CloseChannel, EndConversation, RecordMessage, NlpAnalysis,
        LlmChat, LlmOnePass, LlmToolResults, BackgroundListener, StopListener, OutboundDial, CloseConnection,
        Question {
    @JsonProperty("connectionId")
    private UUID connectionId = WellKnown.EMPTY_ID;

    ConnectionAction(String name) {
        super(name);
    }

    /** Returns the connection the action is aimed at; the all-zero id means the primary connection. */
    public final UUID connectionId() {
        return connectionId;
    }

    /** Aims the action at a connection; null means the primary connection. */
    public final T connectionId(UUID value) {
        this.connectionId = value == null ? WellKnown.EMPTY_ID : value;
        return self();
    }

    @SuppressWarnings("unchecked")
    final T self() {
        return (T) this;
    }
}
