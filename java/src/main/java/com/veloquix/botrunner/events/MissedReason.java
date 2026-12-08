package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Why a call the bot placed did not connect. */
public enum MissedReason {
    /** An unrecognized reason. */
    UNKNOWN("Unknown"),
    /** Nobody answered. */
    NO_ANSWER("NoAnswer"),
    /** The other side declined the call or the line was busy. */
    BUSY("Busy"),
    /** Nobody with the requested skill is reachable right now. */
    UNAVAILABLE("Unavailable"),
    /** The call was cancelled. */
    CANCELLED("Cancelled"),
    /** The requested skill is outside its opening hours. */
    CLOSED("Closed"),
    /** The requested skill does not exist on the account. */
    MISSING_SKILL("MissingSkill");

    private final String wireName;

    MissedReason(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MissedReason fromWire(Object value) {
        return EnumNames.read(values(), MissedReason::wireName, value, UNKNOWN);
    }
}
