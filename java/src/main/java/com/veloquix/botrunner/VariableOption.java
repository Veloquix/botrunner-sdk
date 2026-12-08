package com.veloquix.botrunner;

/** How a variable's value is treated. */
public enum VariableOption {
    /** The value is kept out of transcripts and logs. */
    SENSITIVE,
    /** The value is shown to a human agent the conversation is handed to (never when sensitive). */
    SHARE_WITH_AGENT
}
