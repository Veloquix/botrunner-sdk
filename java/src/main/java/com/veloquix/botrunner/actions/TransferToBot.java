package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;
import java.util.UUID;

/**
 * Hands the caller to another of your bots and ends this bot's part in the call. A TransferStarted
 * event follows, or ConnectionMissed when the other bot could not be reached. Phone calls only.
 */
@JsonTypeName("TransferToBot")
public final class TransferToBot extends BotAction {
    @JsonProperty("applicationId")
    private final UUID applicationId;

    @JsonProperty("reason")
    private String reason;

    @JsonProperty("timeout")
    private int timeout = 20;

    /** Creates the transfer to bot from its name and application id. */
    public TransferToBot(String name, UUID applicationId) {
        super(name);
        this.applicationId = applicationId;
    }

    /** Returns the application id of the bot to hand the caller to. */
    public UUID applicationId() {
        return applicationId;
    }

    /** Returns why, in a few words; the other bot sees it. */
    public String reason() {
        return reason;
    }

    /** Sets why, in a few words; the other bot sees it. */
    public TransferToBot reason(String value) {
        this.reason = value;
        return this;
    }

    /** Returns how long to wait for the other bot. */
    public Duration timeout() {
        return Duration.ofSeconds(timeout);
    }

    /** Sets how long to wait for the other bot, in whole seconds. */
    public TransferToBot timeout(Duration value) {
        this.timeout = (int) value.toSeconds();
        return this;
    }
}
