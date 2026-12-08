package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Reference material read from a file attached to the application. */
@JsonTypeName("DocumentationFile")
public final class DocumentationFile extends Documentation {
    @JsonProperty("path")
    private final String path;

    /** Creates the documentation file from its path. */
    public DocumentationFile(String path) {
        super(null);
        this.path = path;
    }

    /** Returns the file's path, as listed in the conversation's files. */
    public String path() {
        return path;
    }
}
