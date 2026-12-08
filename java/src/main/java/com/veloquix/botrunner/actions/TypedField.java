package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A {@link Field} with a data type such as string, int or boolean. */
public final class TypedField extends Field {
    @JsonProperty("dataType")
    private final String dataType;

    /** Creates the typed field from its name, description and data type. */
    public TypedField(String name, String description, String dataType) {
        super(name, description);
        this.dataType = dataType;
    }

    /** Creates a typed field of type string from its name and description. */
    public TypedField(String name, String description) {
        this(name, description, "string");
    }

    /** Returns the data type. */
    public String dataType() {
        return dataType;
    }
}
