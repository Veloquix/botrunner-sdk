package com.veloquix.botrunner.internal;

import com.fasterxml.jackson.annotation.JsonProperty;

/** A variable as BotRunner sends and receives it. */
public record WireVariable(
        @JsonProperty("value") String value,
        @JsonProperty("isSensitive") boolean sensitive,
        @JsonProperty("availableToAgent") boolean availableToAgent) {
}
