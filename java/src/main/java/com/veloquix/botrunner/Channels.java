package com.veloquix.botrunner;

/** The channels open on a connection; a channel that is not open is null. */
public record Channels(PhoneChannel phone, SmsChannel sms, ChatChannel chat) {
}
