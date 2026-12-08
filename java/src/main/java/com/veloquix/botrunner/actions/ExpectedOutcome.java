package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * One way an LLM chat can finish. The code comes back on the LlmComplete event so you can branch on it.
 */
public final class ExpectedOutcome {
    @JsonProperty("code")
    private final String code;

    @JsonProperty("name")
    private final String name;

    @JsonProperty("description")
    private final String description;

    @JsonProperty("data")
    private final OutcomeData data;

    /** Creates the outcome from its code, name, description and the shape of the data it returns. */
    public ExpectedOutcome(String code, String name, String description, OutcomeData data) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.data = data;
    }

    /** Creates an outcome that returns a piece of text. */
    public static ExpectedOutcome text(String code, String name, String description) {
        return new ExpectedOutcome(code, name, description, new TextOutcomeData());
    }

    /** Creates an outcome that returns a piece of text; {@code howToPopulate} tells the model what to put in it. */
    public static ExpectedOutcome text(String code, String name, String description, String howToPopulate) {
        return new ExpectedOutcome(code, name, description, new TextOutcomeData().howToPopulate(howToPopulate));
    }

    /** Creates an outcome that returns named values. */
    public static ExpectedOutcome values(String code, String name, String description, Field... values) {
        return new ExpectedOutcome(code, name, description, new ValuesOutcomeData(values));
    }

    /** Creates an outcome that returns a JSON document matching the JSON schema you give. */
    public static ExpectedOutcome json(String code, String name, String description, String schema) {
        return new ExpectedOutcome(code, name, description, new JsonOutcomeData().schema(schema));
    }

    /** Creates an outcome that returns a JSON object with the listed properties. */
    public static ExpectedOutcome json(String code, String name, String description, TypedField... properties) {
        return new ExpectedOutcome(code, name, description, new JsonOutcomeData().properties(properties));
    }

    /** Returns the code that comes back when the chat finishes this way. */
    public String code() {
        return code;
    }

    /** Returns the outcome's name. */
    public String name() {
        return name;
    }

    /** Returns the description that tells the model when the chat finishes this way. */
    public String description() {
        return description;
    }

    /** Returns the shape of the data the outcome returns. */
    public OutcomeData data() {
        return data;
    }
}
