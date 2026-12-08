package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Fires when the person presses the phone key. */
@JsonTypeName("DTMFTrigger")
public final class KeyTrigger extends Trigger {
    @JsonProperty("key")
    private final String key;

    /** Creates the key trigger from its name and key. */
    public KeyTrigger(String name, String key) {
        super(name);
        this.key = key;
    }

    /** Returns the phone key to wait for. */
    public String key() {
        return key;
    }
}
