package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** Something the model can use during a chat. The description tells it when. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class Tool permits RequestInput, DocumentSearch, FunctionCall {
    @JsonProperty("name")
    private final String name;

    @JsonProperty("description")
    private final String description;

    /** Creates the tool from its name and description. */
    Tool(String name, String description) {
        this.name = name;
        this.description = description;
    }

    /** Returns the tool's name. */
    public String name() {
        return name;
    }

    /** Returns the description that tells the model when to use the tool. */
    public String description() {
        return description;
    }
}
