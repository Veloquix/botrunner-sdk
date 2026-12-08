package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.internal.WellKnown;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How an LLM chat finished: one of the outcome codes you declared, with whatever data that outcome
 * carries, or a failure.
 */
public final class LlmOutcome {
    private final String code;
    private final String text;
    private final String json;
    private final Map<String, String> values;

    @JsonCreator
    LlmOutcome(
            @JsonProperty("code") String code,
            @JsonProperty("data") String text,
            @JsonProperty("json") String json,
            @JsonProperty("kvPs") List<Map<String, String>> pairs) {
        this.code = code;
        this.text = text;
        this.json = json;

        Map<String, String> flattened = new LinkedHashMap<>();
        for (Map<String, String> pair : pairs == null ? List.<Map<String, String>>of() : pairs) {
            if (pair != null && pair.get("key") != null) {
                flattened.put(pair.get("key"), pair.get("value"));
            }
        }

        this.values = Collections.unmodifiableMap(flattened);
    }

    /** The outcome code the model picked. */
    public String code() {
        return code;
    }

    /** The text of a text outcome, or the reason for a failure. */
    public String text() {
        return text;
    }

    /** The JSON document of a JSON outcome. */
    public String json() {
        return json;
    }

    /** The named values of a values outcome; empty otherwise. */
    public Map<String, String> values() {
        return values;
    }

    /** True when the model gave up or the chat could not be completed. */
    public boolean isFailure() {
        return WellKnown.LLM_FAILURE_CODE.equals(code);
    }
}
