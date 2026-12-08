package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** Who picked up a call the bot placed. */
public enum Answerer {
    /** An unrecognized answerer. */
    UNKNOWN("Unknown"),
    /** A person answered. */
    HUMAN("Human"),
    /** An answering machine answered. */
    MACHINE("Machine"),
    /** Detection ran and could not decide. */
    UNSURE("Unsure"),
    /** The dial asked for no answering-machine detection. */
    NOT_CHECKED("NotChecked");

    private final String wireName;

    Answerer(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static Answerer fromWire(Object value) {
        return EnumNames.read(values(), Answerer::wireName, value, UNKNOWN);
    }
}
