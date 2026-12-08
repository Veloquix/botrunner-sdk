package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Presses phone keys on the call, in order: 0-9, *, #, A-D. */
@JsonTypeName("SendDTMF")
public final class SendDtmf extends ConnectionAction<SendDtmf> {
    @JsonProperty("keys")
    private final String keys;

    /** Creates the send dtmf from its name and keys. */
    public SendDtmf(String name, String keys) {
        super(name);
        this.keys = keys;
    }

    /** Returns the keys to press. */
    public String keys() {
        return keys;
    }
}
