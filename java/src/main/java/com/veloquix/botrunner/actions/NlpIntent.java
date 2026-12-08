package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/** An intent the text can be classified into. */
public final class NlpIntent {
    @JsonProperty("name")
    private final String name;

    @JsonProperty("description")
    private final String description;

    /** Creates the nlp intent from its name and description. */
    public NlpIntent(String name, String description) {
        this.name = name;
        this.description = description;
    }

    /** Returns the intent's name. */
    public String name() {
        return name;
    }

    /** Returns what the intent means. */
    public String description() {
        return description;
    }
}
