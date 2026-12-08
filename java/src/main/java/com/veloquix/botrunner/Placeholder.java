package com.veloquix.botrunner;

/** Builds placeholders that BotRunner fills in wherever it speaks, sends, or prompts with your text. */
public final class Placeholder {
    private Placeholder() {
    }

    /** Replaced with the conversation variable's value; an unknown variable becomes empty. */
    public static String variable(String name) {
        return "$V{" + name + "}";
    }

    /**
     * Replaced with the application secret's value, which is then masked out of the transcript. An
     * unknown secret becomes empty.
     */
    public static String secret(String name) {
        return "$S{" + name + "}";
    }
}
