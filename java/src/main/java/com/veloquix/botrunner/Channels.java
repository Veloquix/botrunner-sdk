package com.veloquix.botrunner;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The channels open on a connection; a channel that is not open is null. */
public record Channels(PhoneChannel phone, @JsonProperty("sms") SMSChannel SMS, ChatChannel chat) {
}
