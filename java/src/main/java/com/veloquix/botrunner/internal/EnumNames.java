package com.veloquix.botrunner.internal;

import java.util.function.Function;

/**
 * Reads enums by their wire name without regard to case. A name this SDK does not know becomes the
 * fallback member instead of an error.
 */
public final class EnumNames {
    private EnumNames() {
    }

    /** Finds the member for a raw JSON value: its wire name, or its position when a number was sent. */
    public static <E extends Enum<E>> E read(E[] members, Function<E, String> wireName, Object raw, E fallback) {
        if (raw instanceof String text) {
            for (E member : members) {
                if (wireName.apply(member).equalsIgnoreCase(text)) {
                    return member;
                }
            }
        } else if (raw instanceof Integer position && position >= 0 && position < members.length) {
            return members[position];
        }

        return fallback;
    }
}
