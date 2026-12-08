package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Web chat: asks the person to phone in and keeps the chat open while they do. */
@JsonTypeName("WebchatCallInInput")
public final class WebchatCallInInput extends AllowedInput {
    @JsonProperty("numberToCall")
    private String numberToCall;

    @JsonProperty("instructions")
    private String instructions;

    /** Creates the webchat call in input with its default settings. */
    public WebchatCallInInput() {
    }

    /** Returns the number to call; null uses the bot's own voice line. */
    public String numberToCall() {
        return numberToCall;
    }

    /** Sets the number to call; null uses the bot's own voice line. */
    public WebchatCallInInput numberToCall(String value) {
        this.numberToCall = value;
        return this;
    }

    /** Returns the instructions shown beside the number. */
    public String instructions() {
        return instructions;
    }

    /** Sets the instructions shown beside the number. */
    public WebchatCallInInput instructions(String value) {
        this.instructions = value;
        return this;
    }
}
