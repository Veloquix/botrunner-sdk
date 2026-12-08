package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Whether a question accepts speech, the phone keypad, or both. */
public enum InputMode {
    /** Speech and the keypad. */
    BOTH("BothAllowed"),
    /** Speech only. */
    VOICE("VoiceAllowed"),
    /** The keypad only. */
    KEYPAD("DTMFAllowed");

    private final String wireName;

    InputMode(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #BOTH}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static InputMode fromWire(Object value) {
        return EnumNames.read(values(), InputMode::wireName, value, BOTH);
    }
}
