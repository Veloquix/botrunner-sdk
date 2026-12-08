package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A named thing with a description the model reads. */
public sealed class Field permits TypedField {
    @JsonProperty("name")
    private final String name;

    @JsonProperty("description")
    private final String description;

    /** Creates the field from its name and description. */
    public Field(String name, String description) {
        this.name = name;
        this.description = description;
    }

    /** Returns the name. */
    public String name() {
        return name;
    }

    /** Returns the description the model reads. */
    public String description() {
        return description;
    }
}
