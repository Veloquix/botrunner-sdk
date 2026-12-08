package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** How a person is talking to the bot. */
public enum ChannelType {
    /** An unrecognized or unspecified channel. */
    UNKNOWN("Unknown"),
    /** A phone call. */
    PHONE("Phone"),
    /** Text messages. */
    SMS("SMS"),
    /** A web chat. */
    CHAT("Chat");

    private final String wireName;

    ChannelType(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ChannelType fromWire(Object value) {
        return EnumNames.read(values(), ChannelType::wireName, value, UNKNOWN);
    }
}
