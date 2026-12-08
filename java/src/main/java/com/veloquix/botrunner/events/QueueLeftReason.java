package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Why a wait in a queue ended without an agent. */
public enum QueueLeftReason {
    /** An unrecognized reason. */
    UNKNOWN("Unknown"),
    /** You asked to leave. */
    LEFT("Left"),
    /** The queue's maximum wait passed. */
    MAX_WAIT("MaxWait"),
    /** Nobody who serves the queue is on shift. */
    NO_AGENTS("NoAgents"),
    /** The queue does not exist or is closed. */
    QUEUE_CLOSED("QueueClosed"),
    /** The queue could not be reached. */
    QUEUE_UNAVAILABLE("QueueUnavailable"),
    /** Another reason; see the event's detail. */
    ENDED("Ended"),
    /** The queue is full, so the caller never got in. */
    QUEUE_FULL("QueueFull");

    private final String wireName;

    QueueLeftReason(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static QueueLeftReason fromWire(Object value) {
        return EnumNames.read(values(), QueueLeftReason::wireName, value, UNKNOWN);
    }
}
