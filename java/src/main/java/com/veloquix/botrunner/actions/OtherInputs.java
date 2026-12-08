package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Lets the person ask for help, say they do not know, or ask for a moment instead of answering. */
@JsonTypeName("OtherInputs")
public final class OtherInputs extends AllowedInput {
    @JsonProperty("allowIDontKnow")
    private boolean allowDontKnow;

    @JsonProperty("allowHelp")
    private boolean allowHelp;

    @JsonProperty("allowWait")
    private boolean allowWait;

    @JsonProperty("maxWaitInMinutes")
    private int maxWaitInMinutes;

    @JsonProperty("onWaitMessage")
    private String onWaitMessage;

    @JsonProperty("onWaitEndedMessage")
    private String onWaitEndedMessage;

    /** Creates the other inputs with its default settings. */
    public OtherInputs() {
    }

    /** Returns whether the person may say they do not know. */
    public boolean allowDontKnow() {
        return allowDontKnow;
    }

    /** Sets whether the person may say they do not know. */
    public OtherInputs allowDontKnow(boolean value) {
        this.allowDontKnow = value;
        return this;
    }

    /** Returns whether the person may ask for help. */
    public boolean allowHelp() {
        return allowHelp;
    }

    /** Sets whether the person may ask for help. */
    public OtherInputs allowHelp(boolean value) {
        this.allowHelp = value;
        return this;
    }

    /** Returns whether the person may ask for a moment. */
    public boolean allowWait() {
        return allowWait;
    }

    /** Sets whether the person may ask for a moment. */
    public OtherInputs allowWait(boolean value) {
        this.allowWait = value;
        return this;
    }

    /** Returns how many minutes the person may take. */
    public int maxWaitInMinutes() {
        return maxWaitInMinutes;
    }

    /** Sets how many minutes the person may take. */
    public OtherInputs maxWaitInMinutes(int value) {
        this.maxWaitInMinutes = value;
        return this;
    }

    /** Returns what is said when the wait starts. */
    public String onWaitMessage() {
        return onWaitMessage;
    }

    /** Sets what is said when the wait starts. */
    public OtherInputs onWaitMessage(String value) {
        this.onWaitMessage = value;
        return this;
    }

    /** Returns what is said when the wait is over. */
    public String onWaitEndedMessage() {
        return onWaitEndedMessage;
    }

    /** Sets what is said when the wait is over. */
    public OtherInputs onWaitEndedMessage(String value) {
        this.onWaitEndedMessage = value;
        return this;
    }
}
