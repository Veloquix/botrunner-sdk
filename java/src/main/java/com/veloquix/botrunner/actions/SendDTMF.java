package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Presses phone keys on the call, in order: 0-9, *, #, A-D. */
@JsonTypeName("SendDTMF")
public final class SendDTMF extends ConnectionAction<SendDTMF> {
    @JsonProperty("keys")
    private final String keys;

    /** Creates the send DTMF from its name and keys. */
    public SendDTMF(String name, String keys) {
        super(name);
        this.keys = keys;
    }

    /** Returns the keys to press. */
    public String keys() {
        return keys;
    }
}
