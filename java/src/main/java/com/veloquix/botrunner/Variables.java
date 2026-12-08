package com.veloquix.botrunner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.veloquix.botrunner.internal.Json;
import com.veloquix.botrunner.internal.WireVariable;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;

/**
 * The conversation's variables: named text values that BotRunner keeps for the life of the conversation
 * and hands back on every event. Read and write them freely; the SDK works out what changed and reports
 * it with your response.
 */
public final class Variables {
    private final Map<String, WireVariable> original = new LinkedHashMap<>();
    private final Map<String, WireVariable> current = new LinkedHashMap<>();

    Variables(Map<String, WireVariable> original) {
        if (original != null) {
            original.forEach((name, variable) -> {
                if (variable != null) {
                    this.original.put(name, variable);
                }
            });
        }

        current.putAll(this.original);
    }

    /** Gets a value, or null when it is not set. */
    public String get(String name) {
        WireVariable variable = current.get(name);
        return variable == null ? null : variable.value();
    }

    /** Gets a value, or {@code fallback} when it is not set. */
    public String get(String name, String fallback) {
        String value = get(name);
        return value == null ? fallback : value;
    }

    /** Gets a value as a whole number; empty when it is not set or is not one. */
    public OptionalInt getInt(String name) {
        try {
            String text = get(name);
            return text == null ? OptionalInt.empty() : OptionalInt.of(Integer.parseInt(text.trim()));
        } catch (NumberFormatException ex) {
            return OptionalInt.empty();
        }
    }

    /** Gets a value as a long whole number; empty when it is not set or is not one. */
    public OptionalLong getLong(String name) {
        try {
            String text = get(name);
            return text == null ? OptionalLong.empty() : OptionalLong.of(Long.parseLong(text.trim()));
        } catch (NumberFormatException ex) {
            return OptionalLong.empty();
        }
    }

    /** Gets a value as a number; empty when it is not set or is not one. */
    public OptionalDouble getDouble(String name) {
        try {
            String text = get(name);
            return text == null ? OptionalDouble.empty() : OptionalDouble.of(Double.parseDouble(text.trim()));
        } catch (NumberFormatException ex) {
            return OptionalDouble.empty();
        }
    }

    /** Gets a value as true or false; empty when it is not set or is neither. */
    public Optional<Boolean> getBoolean(String name) {
        String text = get(name);
        if (text != null && text.trim().equalsIgnoreCase("true")) {
            return Optional.of(true);
        }

        return text != null && text.trim().equalsIgnoreCase("false") ? Optional.of(false) : Optional.empty();
    }

    /**
     * Gets a value converted to {@code type}: text, numbers, booleans, ids and enums are parsed from their
     * plain text, anything else is read as JSON. Empty when it is not set or cannot be read.
     */
    public <T> Optional<T> getJson(String name, Class<T> type) {
        String text = get(name);
        if (text == null) {
            return Optional.empty();
        }

        try {
            return Optional.ofNullable(type.cast(parse(text, type)));
        } catch (IllegalArgumentException | ArithmeticException | JsonProcessingException ex) {
            return Optional.empty();
        }
    }

    /**
     * Sets a value. Text is stored as it is, booleans, numbers, ids and enums as plain text, and anything
     * else as JSON; read it back with {@link #getJson(String, Class)}. Setting null removes the variable.
     * A variable that already exists keeps how it is treated (sensitive, shared with an agent).
     */
    public void set(String name, Object value) {
        String text = toText(value);
        WireVariable existing = current.get(name);
        if (text == null) {
            current.remove(name);
        } else if (existing != null) {
            current.put(name, new WireVariable(text, existing.sensitive(), existing.availableToAgent()));
        } else {
            current.put(name, new WireVariable(text, false, false));
        }
    }

    /**
     * Sets a value and how it is treated, replacing any earlier treatment. A sensitive value is kept out
     * of transcripts and logs; one shared with an agent is shown to a human agent the conversation is
     * handed to (never when sensitive). With no options the value is neither.
     */
    public void set(String name, Object value, VariableOption... options) {
        String text = toText(value);
        if (text == null) {
            current.remove(name);
            return;
        }

        List<VariableOption> chosen = List.of(options);
        current.put(name, new WireVariable(text, chosen.contains(VariableOption.SENSITIVE),
                chosen.contains(VariableOption.SHARE_WITH_AGENT)));
    }

    /** Removes a variable, and says whether it was set. */
    public boolean remove(String name) {
        return current.remove(name) != null;
    }

    /** How many variables are set. */
    public int size() {
        return current.size();
    }

    /** The names of the variables that are set. */
    public Set<String> names() {
        return Collections.unmodifiableSet(current.keySet());
    }

    /** Whether the variable is set. */
    public boolean contains(String name) {
        return current.containsKey(name);
    }

    /** Whether the variable's value is kept out of transcripts and logs. */
    public boolean isSensitive(String name) {
        WireVariable variable = current.get(name);
        return variable != null && variable.sensitive();
    }

    /** Whether the variable's value is shown to a human agent the conversation is handed to. */
    public boolean isSharedWithAgent(String name) {
        WireVariable variable = current.get(name);
        return variable != null && variable.availableToAgent();
    }

    /** A read-only copy of every variable's value, by name. */
    public Map<String, String> asMap() {
        Map<String, String> values = new LinkedHashMap<>();
        current.forEach((name, variable) -> values.put(name, variable.value()));
        return Collections.unmodifiableMap(values);
    }

    List<String> removedNames() {
        return original.keySet().stream().filter(name -> !current.containsKey(name)).toList();
    }

    Map<String, WireVariable> changed() {
        Map<String, WireVariable> changed = new LinkedHashMap<>();
        current.forEach((name, variable) -> {
            if (!variable.equals(original.get(name))) {
                changed.put(name, variable);
            }
        });
        return changed;
    }

    private static Object parse(String text, Class<?> type) throws JsonProcessingException {
        if (type == String.class) {
            return text;
        } else if (type == UUID.class) {
            return UUID.fromString(text.trim());
        } else if (type.isEnum()) {
            for (Object member : type.getEnumConstants()) {
                if (((Enum<?>) member).name().equalsIgnoreCase(text.trim())) {
                    return member;
                }
            }

            throw new IllegalArgumentException("No such member.");
        } else if (type == Boolean.class) {
            if (text.trim().equalsIgnoreCase("true") || text.trim().equalsIgnoreCase("false")) {
                return text.trim().equalsIgnoreCase("true");
            }

            throw new IllegalArgumentException("Not a boolean.");
        } else if (type == Integer.class) {
            return Integer.valueOf(text.trim());
        } else if (type == Long.class) {
            return Long.valueOf(text.trim());
        } else if (type == Short.class) {
            return Short.valueOf(text.trim());
        } else if (type == Byte.class) {
            return Byte.valueOf(text.trim());
        } else if (type == Double.class) {
            return Double.valueOf(text.trim());
        } else if (type == Float.class) {
            return Float.valueOf(text.trim());
        } else if (type == BigDecimal.class) {
            return new BigDecimal(text.trim());
        } else if (type == BigInteger.class) {
            return new BigInteger(text.trim());
        }

        return Json.VARIABLES.readValue(text, type);
    }

    private static String toText(Object value) {
        try {
            return switch (value) {
                case null -> null;
                case String text -> text;
                case Boolean flag -> flag ? "true" : "false";
                case UUID id -> id.toString();
                case Enum<?> member -> member.name();
                case BigDecimal number -> number.toPlainString();
                case Double number -> plain(number);
                case Float number -> plain(Double.parseDouble(number.toString()));
                case Number number when number instanceof Integer || number instanceof Long || number instanceof Short
                        || number instanceof Byte || number instanceof BigInteger -> number.toString();
                default -> Json.VARIABLES.writeValueAsString(value);
            };
        } catch (JsonProcessingException ex) {
            throw new BotRunnerException("The value could not be written as JSON.", ex);
        }
    }

    // 3.0 is stored as "3" and 1.5 as "1.5", never in exponent form.
    private static String plain(double number) {
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            return Double.toString(number);
        }

        BigDecimal exact = new BigDecimal(Double.toString(number)).stripTrailingZeros();
        return exact.scale() < 0 ? exact.setScale(0).toPlainString() : exact.toPlainString();
    }
}
