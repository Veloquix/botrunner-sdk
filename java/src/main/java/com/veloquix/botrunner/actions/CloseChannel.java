package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.ChannelType;

/** Closes one channel of a connection and leaves the others open. */
@JsonTypeName("CloseChannel")
public final class CloseChannel extends ConnectionAction<CloseChannel> {
    @JsonProperty("channel")
    private final ChannelType channel;

    /** Creates the close channel from its name and channel. */
    public CloseChannel(String name, ChannelType channel) {
        super(name);
        this.channel = channel;
    }

    /** Returns the channel to close. */
    public ChannelType channel() {
        return channel;
    }
}
