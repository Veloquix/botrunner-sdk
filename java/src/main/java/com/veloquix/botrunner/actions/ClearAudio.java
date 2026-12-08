package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Stops everything playing or pending on the connection, including an open question. */
@JsonTypeName("ClearAudio")
public final class ClearAudio extends ConnectionAction<ClearAudio> {
    /** Creates the clear audio from its name. */
    public ClearAudio(String name) {
        super(name);
    }
}
