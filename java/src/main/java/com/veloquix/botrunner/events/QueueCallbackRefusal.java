package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Why a callback could not be scheduled. */
public enum QueueCallbackRefusal {
    /** An unrecognized reason. */
    UNKNOWN("Unknown"),
    /** The conversation is not waiting in a queue, or agents are ringing right now. */
    NOT_WAITING("NotWaiting"),
    /** The queue is not offering callbacks at the moment. */
    NOT_OFFERED("NotOffered"),
    /** The number is not usable. */
    INVALID_NUMBER("InvalidNumber"),
    /** The queue could not be reached. */
    QUEUE_UNAVAILABLE("QueueUnavailable");

    private final String wireName;

    QueueCallbackRefusal(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static QueueCallbackRefusal fromWire(Object value) {
        return EnumNames.read(values(), QueueCallbackRefusal::wireName, value, UNKNOWN);
    }
}
