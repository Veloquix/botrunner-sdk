package com.veloquix.botrunner.events;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.Map;
import java.util.UUID;

/**
 * A phone call arrived. Usually the first event of a conversation. {@code mayBeJunk} is true when
 * the call looks like spam or an autodialer, and {@code transferredFrom} is set when another bot
 * handed this caller over.
 */
public record CallReceived(
        String type,
        UUID connectionId,
        ChannelType channel,
        boolean mayBeJunk,
        @JsonProperty("sipHeaders") Map<String, String> SIPHeaders,
        BotTransferOrigin transferredFrom) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public CallReceived {
        SIPHeaders = Defaults.map(SIPHeaders);
    }
}
