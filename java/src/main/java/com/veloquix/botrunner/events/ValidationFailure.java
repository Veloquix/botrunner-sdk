package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.veloquix.botrunner.internal.EnumNames;

/** A rule an otherwise usable answer broke. */
public enum ValidationFailure {
    /** An unrecognized rule. */
    UNKNOWN("Unknown"),
    /** Shorter than the minimum length. */
    BELOW_MIN_LENGTH("BelowMinLength"),
    /** Longer than the maximum length. */
    ABOVE_MAX_LENGTH("AboveMaxLength"),
    /** Did not match the regular expression. */
    FAILED_REGEX("FailedRegex"),
    /** Had decimals where none are allowed. */
    NO_DECIMALS_ALLOWED("NoDecimalsAllowed"),
    /** Carried an intent that was not offered. */
    WRONG_INTENT("WrongIntent"),
    /** Was read with low confidence. */
    LOW_CONFIDENCE("LowConfidence");

    private final String wireName;

    ValidationFailure(String wireName) {
        this.wireName = wireName;
    }

    /** The name BotRunner uses for this value. */
    @JsonValue
    public String wireName() {
        return wireName;
    }

    /** Finds the value for a name sent by BotRunner, ignoring case; anything unrecognized is {@link #UNKNOWN}. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ValidationFailure fromWire(Object value) {
        return EnumNames.read(values(), ValidationFailure::wireName, value, UNKNOWN);
    }
}
