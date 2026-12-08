package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Sends a one-off text message that expects no reply. */
@JsonTypeName("SendSMS")
public final class SendSms extends BotAction {
    @JsonProperty("message")
    private final String message;

    @JsonProperty("toNumber")
    private String toNumber;

    /** Creates the send sms from its name and message. */
    public SendSms(String name, String message) {
        super(name);
        this.message = message;
    }

    /** Returns the text to send. */
    public String message() {
        return message;
    }

    /** Returns the number to text; null texts the person the bot is talking to. */
    public String toNumber() {
        return toNumber;
    }

    /** Sets the number to text; null texts the person the bot is talking to. */
    public SendSms toNumber(String value) {
        this.toNumber = value;
        return this;
    }
}
