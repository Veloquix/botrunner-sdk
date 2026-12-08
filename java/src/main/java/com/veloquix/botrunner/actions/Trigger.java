package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** What a background listener waits for. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class Trigger permits KeywordTrigger, KeyTrigger {
    @JsonProperty("name")
    private final String name;

    /** Creates the trigger from its name. */
    Trigger(String name) {
        this.name = name;
    }

    /** Returns the trigger's name. */
    public String name() {
        return name;
    }
}
