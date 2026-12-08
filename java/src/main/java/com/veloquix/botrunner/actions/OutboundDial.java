package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;

/**
 * Calls the person the bot is already talking to on another channel, such as from a web chat. An
 * OutboundCallStarted or ConnectionMissed event follows. Outbound calling must be enabled for the
 * application.
 */
@JsonTypeName("OutboundDial")
public final class OutboundDial extends ConnectionAction<OutboundDial> {
    @JsonProperty("to")
    private final String to;

    @JsonProperty("from")
    private String from;

    @JsonProperty("timeout")
    private int timeout = 30;

    @JsonProperty("useAMD")
    private boolean detectAnsweringMachine = true;

    /** Creates the outbound dial from its name and to. */
    public OutboundDial(String name, String to) {
        super(name);
        this.to = to;
    }

    /** Returns the number to call, in E.164 form. */
    public String to() {
        return to;
    }

    /** Returns the caller ID: one of the bot's own voice numbers, in E.164 form. */
    public String from() {
        return from;
    }

    /** Sets the caller ID: one of the bot's own voice numbers, in E.164 form. */
    public OutboundDial from(String value) {
        this.from = value;
        return this;
    }

    /** Returns how long to ring. */
    public Duration timeout() {
        return Duration.ofSeconds(timeout);
    }

    /** Sets how long to ring, in whole seconds. */
    public OutboundDial timeout(Duration value) {
        this.timeout = (int) value.toSeconds();
        return this;
    }

    /** Returns whether to check if a person or a machine answered before reporting the call as made. */
    public boolean detectAnsweringMachine() {
        return detectAnsweringMachine;
    }

    /** Sets whether to check if a person or a machine answered before reporting the call as made. */
    public OutboundDial detectAnsweringMachine(boolean value) {
        this.detectAnsweringMachine = value;
        return this;
    }
}
