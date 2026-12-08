package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * A {@link Prompt} kept in a JSON file attached to the application. The file's contents replace every
 * other property.
 */
@JsonTypeName("SystemPromptFile")
public final class PromptFile extends Prompt {
    @JsonProperty("path")
    private final String path;

    /** Creates the prompt file from its path. */
    public PromptFile(String path) {
        this.path = path;
    }

    /** Returns the file's path, as listed in the conversation's files. */
    public String path() {
        return path;
    }
}
