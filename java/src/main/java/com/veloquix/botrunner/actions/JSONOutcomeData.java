package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** An outcome's data as a JSON document. */
@JsonTypeName("JSONOutcomeData")
public final class JSONOutcomeData extends OutcomeData {
    @JsonProperty("schema")
    private String schema;

    @JsonProperty("properties")
    private List<TypedField> properties = new ArrayList<>();

    /** Creates the JSON outcome data with its default settings. */
    public JSONOutcomeData() {
    }

    /** Returns a full JSON schema for the response; use this or the properties, not both. */
    public String schema() {
        return schema;
    }

    /** Sets a full JSON schema for the response; use this or the properties, not both. */
    public JSONOutcomeData schema(String value) {
        this.schema = value;
        return this;
    }

    /** Returns the properties of the JSON object to return; the list can be changed in place. */
    public List<TypedField> properties() {
        return properties;
    }

    /** Sets the properties of the JSON object to return. */
    public JSONOutcomeData properties(TypedField... values) {
        this.properties = new ArrayList<>(Arrays.asList(values));
        return this;
    }
}
