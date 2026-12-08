package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Hangs up one connection and keeps the conversation going on the other. */
@JsonTypeName("CloseConnection")
public final class CloseConnection extends ConnectionAction<CloseConnection> {
    /** Creates the close connection from its name. */
    public CloseConnection(String name) {
        super(name);
    }
}
