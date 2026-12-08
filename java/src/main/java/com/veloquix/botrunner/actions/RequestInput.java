package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Lets the model talk with the person. Without it the model can only use tools and finish. */
@JsonTypeName("RequestInput")
public final class RequestInput extends Tool {
    /** Creates the tool. */
    public RequestInput() {
        super("RequestInput", "Ask the user a question and wait for their reply.");
    }
}
