package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Takes the caller out of the queue they are waiting in; a QueueLeft event follows. */
@JsonTypeName("LeaveQueue")
public final class LeaveQueue extends BotAction {
    /** Creates the leave queue from its name. */
    public LeaveQueue(String name) {
        super(name);
    }
}
