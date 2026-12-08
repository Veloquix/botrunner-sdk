package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** What happens to a bridged call when one side hangs up. */
public enum CloseStrategy {
    /** The conversation ends as soon as either side hangs up. */
    END_ON_HANGUP("EndOnHangup"),
    /** The conversation stays alive whoever hangs up; you receive a ConnectionClosed event. */
    KEEP_ALIVE("KeepAlive"),
    /** Ends when the user hangs up; survives the agent hanging up. */
    KEEP_ALIVE_FOR_USER("KeepAliveForUser"),
    /** Ends when the agent hangs up; survives the user hanging up. */
    KEEP_ALIVE_FOR_AGENT("KeepAliveForAgent");

    private final String wireName;

    CloseStrategy(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #END_ON_HANGUP}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static CloseStrategy fromWire(Object value) {
        return EnumNames.read(values(), CloseStrategy::wireName, value, END_ON_HANGUP);
    }
}
