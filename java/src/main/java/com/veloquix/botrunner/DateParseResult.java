package com.veloquix.botrunner;

/** How confidently a run of digits could be read as a date. */
public enum DateParseResult {
    /** Exactly one date fits. */
    RESOLVED,
    /** Two dates fit; ask the person which one they meant. */
    INDETERMINATE,
    /** No date fits. */
    UNPARSEABLE
}
