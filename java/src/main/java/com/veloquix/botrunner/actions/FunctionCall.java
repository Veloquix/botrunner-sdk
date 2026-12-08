package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A function your bot implements. When the model calls it you receive an LlmToolCalls event with the
 * parameters it chose; answer with {@link LlmToolResults}.
 */
@JsonTypeName("FunctionCall")
public final class FunctionCall extends Tool {
    @JsonProperty("parameters")
    private List<TypedField> parameters = new ArrayList<>();

    @JsonProperty("responseDescription")
    private String responseDescription;

    @JsonProperty("responseValues")
    private List<TypedField> responseValues = new ArrayList<>();

    /** Creates the function call from its name and description. */
    public FunctionCall(String name, String description) {
        super(name, description);
    }

    /** Returns the parameters the model fills in; the list can be changed in place. */
    public List<TypedField> parameters() {
        return parameters;
    }

    /** Sets the parameters the model fills in. */
    public FunctionCall parameters(TypedField... values) {
        this.parameters = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns what the function returns, in plain language. */
    public String responseDescription() {
        return responseDescription;
    }

    /** Sets what the function returns, in plain language. */
    public FunctionCall responseDescription(String value) {
        this.responseDescription = value;
        return this;
    }

    /** Returns the values the function returns; the list can be changed in place. */
    public List<TypedField> responseValues() {
        return responseValues;
    }

    /** Sets the values the function returns. */
    public FunctionCall responseValues(TypedField... values) {
        this.responseValues = new ArrayList<>(Arrays.asList(values));
        return this;
    }
}
