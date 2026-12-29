package com.veloquix.botrunner;

import java.time.Duration;

/** A call for the bot to place. */
public final class OutboundCall {
    private final String to;
    private final String from;
    private int timeoutSeconds = 30;
    private boolean detectAnsweringMachine = true;
    private String actionName;

    /** Creates the call from the number to call and the bot's number to call from. */
    public OutboundCall(String to, String from) {
        this.to = to;
        this.from = from;
    }

    /** Returns the number to call, in E.164 form. */
    public String to() {
        return to;
    }

    /** Returns the caller ID: one of the bot's own voice numbers, in E.164 form. */
    public String from() {
        return from;
    }

    /** Returns how long to let it ring. */
    public Duration timeout() {
        return Duration.ofSeconds(timeoutSeconds);
    }

    /**
     * Sets how long to let it ring, in whole seconds from 1 to 120. Keep it short enough to stay out
     * of voicemail.
     */
    public OutboundCall timeout(Duration value) {
        this.timeoutSeconds = (int) value.toSeconds();
        return this;
    }

    /** Returns whether to work out, once the call is answered, if a person or a machine picked up. */
    public boolean detectAnsweringMachine() {
        return detectAnsweringMachine;
    }

    /** Sets whether to work out, once the call is answered, if a person or a machine picked up. */
    public OutboundCall detectAnsweringMachine(boolean value) {
        this.detectAnsweringMachine = value;
        return this;
    }

    /** Returns the action name your handler sees for this dial; null when none was set. */
    public String actionName() {
        return actionName;
    }

    /** Sets the action name your handler sees for this dial. Optional. */
    public OutboundCall actionName(String value) {
        this.actionName = value;
        return this;
    }
}
