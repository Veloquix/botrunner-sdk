package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.InputMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Accepts one option from a menu; each option is a phone key plus the words that also select it. */
@JsonTypeName("DTMFInput")
public final class DtmfInput extends AllowedInput {
    @JsonProperty("allowedEntries")
    private List<MenuOption> options;

    @JsonProperty("voiceAndDTMFUsage")
    private InputMode mode = InputMode.BOTH;

    /** Creates the dtmf input from its options. */
    public DtmfInput(MenuOption... options) {
        this.options = new ArrayList<>(Arrays.asList(options));
    }

    /** Returns the menu's options; the list can be changed in place. */
    public List<MenuOption> options() {
        return options;
    }

    /** Returns whether speech, the keypad, or both are accepted. */
    public InputMode mode() {
        return mode;
    }

    /** Sets whether speech, the keypad, or both are accepted. */
    public DtmfInput mode(InputMode value) {
        this.mode = value;
        return this;
    }
}
