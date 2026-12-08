package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.InputMode;

/** Accepts a yes or a no. */
@JsonTypeName("YesNoInput")
public final class YesNoInput extends AllowedInput {
    @JsonProperty("voiceAndDTMFUsage")
    private InputMode mode = InputMode.BOTH;

    /** Creates the yes no input with its default settings. */
    public YesNoInput() {
    }

    /** Returns whether speech, the keypad, or both are accepted. */
    public InputMode mode() {
        return mode;
    }

    /** Sets whether speech, the keypad, or both are accepted. */
    public YesNoInput mode(InputMode value) {
        this.mode = value;
        return this;
    }
}
