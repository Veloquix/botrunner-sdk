package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * One thing for BotRunner to do. Actions run in the order you add them. Every action has a name; it
 * comes back as the conversation's last action so you know where the conversation is.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class BotAction permits ConnectionAction, SendSMS, DialConnection, DialSkill, ConnectCall,
        Connect, TransferToBot, EnterQueue, LeaveQueue, RequestCallback {
    @JsonProperty("name")
    private final String name;

    BotAction(String name) {
        this.name = name;
    }

    /** Returns the action's name. */
    public final String name() {
        return name;
    }
}
