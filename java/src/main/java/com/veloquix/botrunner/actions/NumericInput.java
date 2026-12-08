package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.InputMode;

/** Accepts a number, spoken or keyed. Lengths count digits. */
@JsonTypeName("NumericInput")
public final class NumericInput extends AllowedInput {
    @JsonProperty("minLength")
    private Integer minLength;

    @JsonProperty("maxLength")
    private Integer maxLength;

    @JsonProperty("allowDecimal")
    private boolean allowDecimal;

    @JsonProperty("regexValidation")
    private String pattern;

    @JsonProperty("finishDTMFKey")
    private String finishKey;

    @JsonProperty("voiceAndDTMFUsage")
    private InputMode mode = InputMode.BOTH;

    /** Creates the numeric input with its default settings. */
    public NumericInput() {
    }

    /** Returns the fewest digits accepted; null for no limit. */
    public Integer minLength() {
        return minLength;
    }

    /** Sets the fewest digits accepted; null for no limit. */
    public NumericInput minLength(Integer value) {
        this.minLength = value;
        return this;
    }

    /** Returns the most digits accepted; null for no limit. */
    public Integer maxLength() {
        return maxLength;
    }

    /** Sets the most digits accepted; null for no limit. */
    public NumericInput maxLength(Integer value) {
        this.maxLength = value;
        return this;
    }

    /** Returns whether decimals are accepted. */
    public boolean allowDecimal() {
        return allowDecimal;
    }

    /** Sets whether decimals are accepted. */
    public NumericInput allowDecimal(boolean value) {
        this.allowDecimal = value;
        return this;
    }

    /** Returns a regular expression the answer must match. */
    public String pattern() {
        return pattern;
    }

    /** Sets a regular expression the answer must match. */
    public NumericInput pattern(String value) {
        this.pattern = value;
        return this;
    }

    /** Returns the phone key that ends keyed entry, e.g. "#". */
    public String finishKey() {
        return finishKey;
    }

    /** Sets the phone key that ends keyed entry, e.g. "#". */
    public NumericInput finishKey(String value) {
        this.finishKey = value;
        return this;
    }

    /** Returns whether speech, the keypad, or both are accepted. */
    public InputMode mode() {
        return mode;
    }

    /** Sets whether speech, the keypad, or both are accepted. */
    public NumericInput mode(InputMode value) {
        this.mode = value;
        return this;
    }
}
