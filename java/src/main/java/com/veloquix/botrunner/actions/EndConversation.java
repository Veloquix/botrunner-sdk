package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Ends the conversation. Nothing added after it will run. */
@JsonTypeName("EndConversation")
public final class EndConversation extends ConnectionAction<EndConversation> {
    /** Creates the end conversation from its name. */
    public EndConversation(String name) {
        super(name);
    }
}
