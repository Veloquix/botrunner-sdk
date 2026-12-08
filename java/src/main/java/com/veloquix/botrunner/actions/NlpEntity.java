package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A value to pull out of the text. */
public final class NlpEntity {
    @JsonProperty("name")
    private final String name;

    @JsonProperty("description")
    private String description;

    @JsonProperty("dataType")
    private String dataType = "string";

    @JsonProperty("allowedValues")
    private List<String> allowedValues;

    @JsonProperty("properties")
    private List<NlpEntity> properties;

    @JsonProperty("required")
    private boolean required;

    /** Creates the nlp entity from its name. */
    public NlpEntity(String name) {
        this.name = name;
    }

    /** Returns the entity's name. */
    public String name() {
        return name;
    }

    /** Returns what the value is. */
    public String description() {
        return description;
    }

    /** Sets what the value is. */
    public NlpEntity description(String value) {
        this.description = value;
        return this;
    }

    /** Returns the data type: string, integer, number, boolean, or object. */
    public String dataType() {
        return dataType;
    }

    /** Sets the data type: string, integer, number, boolean, or object. */
    public NlpEntity dataType(String value) {
        this.dataType = value;
        return this;
    }

    /** Returns the values the entity is restricted to; null when not set. */
    public List<String> allowedValues() {
        return allowedValues;
    }

    /** Sets the values the entity is restricted to. */
    public NlpEntity allowedValues(String... values) {
        this.allowedValues = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the nested members when the data type is object; null when not set. */
    public List<NlpEntity> properties() {
        return properties;
    }

    /** Sets the nested members when the data type is object. */
    public NlpEntity properties(NlpEntity... values) {
        this.properties = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns whether the value must be found. */
    public boolean required() {
        return required;
    }

    /** Sets whether the value must be found. */
    public NlpEntity required(boolean value) {
        this.required = value;
        return this;
    }
}
