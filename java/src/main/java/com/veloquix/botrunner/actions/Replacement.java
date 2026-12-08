package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A regular-expression substitution; matching is case-insensitive. */
public final class Replacement {
    @JsonProperty("regex")
    private final String regex;

    @JsonProperty("replacement")
    private final String replacement;

    /** Creates the replacement from its regex and replacement. */
    public Replacement(String regex, String replacement) {
        this.regex = regex;
        this.replacement = replacement;
    }

    /** Returns the regular expression to look for. */
    public String regex() {
        return regex;
    }

    /** Returns the text to put in its place. */
    public String replacement() {
        return replacement;
    }
}
