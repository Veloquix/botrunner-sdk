package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.fail;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

/** Reads the shared fixtures in {@code spec/fixtures} that every language's SDK is tested against. */
final class Fixtures {
    private static final Path ROOT = Path.of("..", "spec", "fixtures");
    private static final ObjectMapper PLAIN = new ObjectMapper();

    private Fixtures() {
    }

    static String read(String name) {
        try {
            return Files.readString(ROOT.resolve(name));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    static JsonNode parse(String json) {
        try {
            return PLAIN.readTree(json);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Compares a response with its fixture as JSON, ignoring formatting and property order. */
    static void assertMatches(String name, String actualJson) {
        String difference = difference("$", parse(read(name)), parse(actualJson));
        if (difference != null) {
            fail(name + " differs at " + difference + "\nActual: " + actualJson);
        }
    }

    // Strict tree equality, except that numbers compare by value so 1 and 1.0 are the same number.
    private static String difference(String path, JsonNode expected, JsonNode actual) {
        if (expected.isNumber() && actual.isNumber()) {
            return expected.decimalValue().compareTo(actual.decimalValue()) == 0 ? null : describe(path, expected, actual);
        }

        if (expected.isObject() && actual.isObject()) {
            Set<String> expectedNames = new TreeSet<>();
            Set<String> actualNames = new TreeSet<>();
            expected.fieldNames().forEachRemaining(expectedNames::add);
            actual.fieldNames().forEachRemaining(actualNames::add);
            if (!expectedNames.equals(actualNames)) {
                return path + ": expected properties " + expectedNames + " but found " + actualNames;
            }

            for (String property : expectedNames) {
                String difference = difference(path + "." + property, expected.get(property), actual.get(property));
                if (difference != null) {
                    return difference;
                }
            }

            return null;
        }

        if (expected.isArray() && actual.isArray()) {
            if (expected.size() != actual.size()) {
                return path + ": expected " + expected.size() + " items but found " + actual.size();
            }

            for (int i = 0; i < expected.size(); i++) {
                String difference = difference(path + "[" + i + "]", expected.get(i), actual.get(i));
                if (difference != null) {
                    return difference;
                }
            }

            return null;
        }

        return expected.equals(actual) ? null : describe(path, expected, actual);
    }

    private static String describe(String path, JsonNode expected, JsonNode actual) {
        return path + ": expected " + expected + " but found " + actual;
    }
}
