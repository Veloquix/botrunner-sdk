package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/** One choice in a web chat list: what the person sees and the value you get back. */
public final class Choice {
    @JsonProperty("value")
    private final String value;

    @JsonProperty("label")
    private final String label;

    /** Creates the choice from its value and label. */
    public Choice(String value, String label) {
        this.value = value;
        this.label = label;
    }

    /** Creates a choice whose label is the same as its value. */
    public Choice(String value) {
        this(value, value);
    }

    /** Returns the value you get back. */
    public String value() {
        return value;
    }

    /** Returns what the person sees. */
    public String label() {
        return label;
    }
}
