package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;

/**
 * Calls a second party while the original caller stays with the bot. A ConnectionMade or
 * ConnectionMissed event follows; bridge the two with {@link Connect}.
 */
@JsonTypeName("DialConnection")
public final class DialConnection extends BotAction {
    @JsonProperty("to")
    private final String to;

    @JsonProperty("asOtherConnection")
    private boolean presentCallerNumber;

    @JsonProperty("timeout")
    private int timeout = 30;

    @JsonProperty("useAMD")
    private boolean detectAnsweringMachine = true;

    /** Creates the dial connection from its name and to. */
    public DialConnection(String name, String to) {
        super(name);
        this.to = to;
    }

    /** Returns the number to call. */
    public String to() {
        return to;
    }

    /** Returns whether the original caller's number is shown as the caller ID instead of the bot's. */
    public boolean presentCallerNumber() {
        return presentCallerNumber;
    }

    /** Sets whether the original caller's number is shown as the caller ID instead of the bot's. */
    public DialConnection presentCallerNumber(boolean value) {
        this.presentCallerNumber = value;
        return this;
    }

    /** Returns how long to ring; keep it short enough to stay out of voicemail. */
    public Duration timeout() {
        return Duration.ofSeconds(timeout);
    }

    /** Sets how long to ring; keep it short enough to stay out of voicemail, in whole seconds. */
    public DialConnection timeout(Duration value) {
        this.timeout = (int) value.toSeconds();
        return this;
    }

    /** Returns whether to check if a person or a machine answered before reporting the call as made. */
    public boolean detectAnsweringMachine() {
        return detectAnsweringMachine;
    }

    /** Sets whether to check if a person or a machine answered before reporting the call as made. */
    public DialConnection detectAnsweringMachine(boolean value) {
        this.detectAnsweringMachine = value;
        return this;
    }
}
