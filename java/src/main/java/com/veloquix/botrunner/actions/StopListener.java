package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Stops one background listener by name, or all of them when no name is given. */
@JsonTypeName("StopListener")
public final class StopListener extends ConnectionAction<StopListener> {
    @JsonProperty("listenerName")
    private String listenerName = "";

    /** Creates the stop listener from its name. */
    public StopListener(String name) {
        super(name);
    }

    /** Returns the name of the listener to stop; empty stops them all. */
    public String listenerName() {
        return listenerName;
    }

    /** Sets the name of the listener to stop; empty stops them all. */
    public StopListener listenerName(String value) {
        this.listenerName = value;
        return this;
    }
}
