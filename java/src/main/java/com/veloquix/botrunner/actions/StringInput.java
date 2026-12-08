package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.InputMode;

/** Accepts free text, optionally limited by length or a regular expression. */
@JsonTypeName("StringInput")
public final class StringInput extends AllowedInput {
    @JsonProperty("minLength")
    private Integer minLength;

    @JsonProperty("maxLength")
    private Integer maxLength;

    @JsonProperty("regexValidation")
    private String pattern;

    @JsonProperty("finishDTMFKey")
    private String finishKey;

    @JsonProperty("voiceAndDTMFUsage")
    private InputMode mode = InputMode.BOTH;

    /** Creates the string input with its default settings. */
    public StringInput() {
    }

    /** Returns the fewest characters accepted; null for no limit. */
    public Integer minLength() {
        return minLength;
    }

    /** Sets the fewest characters accepted; null for no limit. */
    public StringInput minLength(Integer value) {
        this.minLength = value;
        return this;
    }

    /** Returns the most characters accepted; null for no limit. */
    public Integer maxLength() {
        return maxLength;
    }

    /** Sets the most characters accepted; null for no limit. */
    public StringInput maxLength(Integer value) {
        this.maxLength = value;
        return this;
    }

    /** Returns a regular expression the answer must match. */
    public String pattern() {
        return pattern;
    }

    /** Sets a regular expression the answer must match. */
    public StringInput pattern(String value) {
        this.pattern = value;
        return this;
    }

    /** Returns the phone key that ends keyed entry, e.g. "#". */
    public String finishKey() {
        return finishKey;
    }

    /** Sets the phone key that ends keyed entry, e.g. "#". */
    public StringInput finishKey(String value) {
        this.finishKey = value;
        return this;
    }

    /** Returns whether speech, the keypad, or both are accepted. */
    public InputMode mode() {
        return mode;
    }

    /** Sets whether speech, the keypad, or both are accepted. */
    public StringInput mode(InputMode value) {
        this.mode = value;
        return this;
    }
}
