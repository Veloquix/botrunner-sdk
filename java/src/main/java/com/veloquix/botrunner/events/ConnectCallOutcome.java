package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** How a ConnectCall went. */
public enum ConnectCallOutcome {
    /** An outcome this version of the SDK does not know. BotRunner never sends it. */
    UNKNOWN("Unknown"),
    /** The caller and whoever answered are talking. Either of them hanging up ends the conversation. */
    CONNECTED("Connected"),
    /** It rang out. */
    NO_ANSWER("NoAnswer"),
    /** The call was declined, or the line was busy. */
    REFUSED("Refused"),
    /**
     * Nobody could be rung: no agent holding the skill is reachable, the number is not one the account
     * may call, or someone is already being rung or is on the call.
     */
    UNAVAILABLE("Unavailable"),
    /** The skill is outside its opening hours. Nobody was rung. */
    CLOSED("Closed"),
    /** The account has no such skill or location, or the request named nothing to ring. */
    NOT_FOUND("NotFound"),
    /** The caller's call ended before anyone was joined to it. */
    CALLER_HUNG_UP("CallerHungUp");

    private final String wireName;

    ConnectCallOutcome(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ConnectCallOutcome fromWire(Object value) {
        return EnumNames.read(values(), ConnectCallOutcome::wireName, value, UNKNOWN);
    }
}
