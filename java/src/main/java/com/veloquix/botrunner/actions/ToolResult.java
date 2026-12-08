package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.LinkedHashMap;
import java.util.Map;

/** What one function returned, or why it could not run. */
public final class ToolResult {
    @JsonProperty("name")
    private final String name;

    @JsonProperty("values")
    private final Map<String, String> values;

    @JsonProperty("error")
    private String error;

    /** Creates the result of a function that ran, from its name and the values it returned. */
    public ToolResult(String name, Map<String, String> values) {
        this.name = name;
        this.values = values;
    }

    /** Returns the function's name. */
    public String name() {
        return name;
    }

    /** Returns the returned values, keyed by the response names the function declared. */
    public Map<String, String> values() {
        return values;
    }

    /** Returns why the function could not run; null when it ran. */
    public String error() {
        return error;
    }

    /** Sets why the function could not run; null when it ran. */
    public ToolResult error(String value) {
        this.error = value;
        return this;
    }

    /** Creates a result reporting that the function could not run; the model is told. */
    public static ToolResult failed(String name, String error) {
        ToolResult result = new ToolResult(name, new LinkedHashMap<>());
        result.error = error;
        return result;
    }
}
