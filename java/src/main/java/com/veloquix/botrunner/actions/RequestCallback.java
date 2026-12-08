package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * Asks the queue to call the person back instead of holding. Only valid after the queue offered it. A
 * QueueCallbackScheduled or QueueCallbackRefused event follows.
 */
@JsonTypeName("RequestCallback")
public final class RequestCallback extends BotAction {
    @JsonProperty("number")
    private String number;

    /** Creates the request callback from its name. */
    public RequestCallback(String name) {
        super(name);
    }

    /** Returns the number to call back; null uses the number the caller is on. */
    public String number() {
        return number;
    }

    /** Sets the number to call back; null uses the number the caller is on. */
    public RequestCallback number(String value) {
        this.number = value;
        return this;
    }
}
