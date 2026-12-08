package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Reference material for the model, written inline. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonTypeName("Documentation")
public sealed class Documentation permits DocumentationFile {
    @JsonProperty("rawText")
    private final String text;

    /** Creates the documentation from its text. */
    public Documentation(String text) {
        this.text = text;
    }

    /** Returns the reference text. */
    public String text() {
        return text;
    }
}
