package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;
import java.util.UUID;

/**
 * Takes a voicemail: beeps, then records until the caller hangs up, goes quiet, presses a key or runs
 * out of time. Say your own "leave a message" prompt first.
 */
@JsonTypeName("RecordMessage")
public final class RecordMessage extends ConnectionAction<RecordMessage> {
    @JsonProperty("skillId")
    private UUID skillId;

    @JsonProperty("maxSeconds")
    private int maxDuration = 120;

    @JsonProperty("languageCode")
    private String language;

    /** Creates the record message from its name. */
    public RecordMessage(String name) {
        super(name);
    }

    /** Returns the skill whose team receives the message; null leaves it for the whole account. */
    public UUID skillId() {
        return skillId;
    }

    /** Sets the skill whose team receives the message; null leaves it for the whole account. */
    public RecordMessage skillId(UUID value) {
        this.skillId = value;
        return this;
    }

    /** Returns the longest message to record. */
    public Duration maxDuration() {
        return Duration.ofSeconds(maxDuration);
    }

    /** Sets the longest message to record, in whole seconds. */
    public RecordMessage maxDuration(Duration value) {
        this.maxDuration = (int) value.toSeconds();
        return this;
    }

    /** Returns the language the caller is expected to speak. */
    public String language() {
        return language;
    }

    /** Sets the language the caller is expected to speak. */
    public RecordMessage language(String value) {
        this.language = value;
        return this;
    }
}
