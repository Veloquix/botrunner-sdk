package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Why an answer could not be used. */
public enum InvalidReason {
    /** An unrecognized reason. */
    UNKNOWN("Unknown"),
    /** Something was heard, but it could not be recognized as speech. */
    NOISE("Noise"),
    /** The person did not answer in time. */
    SILENCE("Silence"),
    /** The answer did not match anything the question accepts. */
    NO_MATCH("NoMatch");

    private final String wireName;

    InvalidReason(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static InvalidReason fromWire(Object value) {
        return EnumNames.read(values(), InvalidReason::wireName, value, UNKNOWN);
    }
}
