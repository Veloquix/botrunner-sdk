package com.veloquix.botrunner.internal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns values BotRunner left out into the empty value the SDK promises instead of null. */
public final class Defaults {
    private Defaults() {
    }

    /** A read-only copy of the list; empty when it is null. */
    public static <T> List<T> list(List<T> values) {
        return values == null ? List.of() : Collections.unmodifiableList(new ArrayList<>(values));
    }

    /** A read-only copy of the map; empty when it is null. */
    public static <K, V> Map<K, V> map(Map<K, V> values) {
        return values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /** The value, or the fallback when it is null. */
    public static <T> T or(T value, T fallback) {
        return value == null ? fallback : value;
    }
}
