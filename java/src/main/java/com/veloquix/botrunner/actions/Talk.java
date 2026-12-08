package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.ChannelType;

/** Says something to the person: spoken on a call, sent as a message elsewhere. */
@JsonTypeName("Talk")
public final class Talk extends ConnectionAction<Talk> {
    @JsonProperty("message")
    private final String message;

    @JsonProperty("spokenMessage")
    private String spokenMessage;

    @JsonProperty("usesSSML")
    private boolean usesSsml;

    @JsonProperty("languageCode")
    private String language;

    @JsonProperty("channelType")
    private ChannelType channel = ChannelType.UNKNOWN;

    @JsonProperty("voice")
    private String voice;

    @JsonProperty("canRecord")
    private boolean record = true;

    /** Creates the talk from its name and message. */
    public Talk(String name, String message) {
        super(name);
        this.message = message;
    }

    /** Returns the text shown in chat and recorded in the transcript. */
    public String message() {
        return message;
    }

    /** Returns the optional phone-only wording, for pronunciation hints or SSML. */
    public String spokenMessage() {
        return spokenMessage;
    }

    /** Sets the optional phone-only wording, for pronunciation hints or SSML. */
    public Talk spokenMessage(String value) {
        this.spokenMessage = value;
        return this;
    }

    /** Returns whether the wording is SSML. */
    public boolean usesSsml() {
        return usesSsml;
    }

    /** Sets whether the wording is SSML. */
    public Talk usesSsml(boolean value) {
        this.usesSsml = value;
        return this;
    }

    /** Returns the language to use; defaults to the conversation's language. */
    public String language() {
        return language;
    }

    /** Sets the language to use; defaults to the conversation's language. */
    public Talk language(String value) {
        this.language = value;
        return this;
    }

    /** Returns the channel to use; defaults to the channel the conversation is happening on. */
    public ChannelType channel() {
        return channel;
    }

    /** Sets the channel to use; defaults to the channel the conversation is happening on. */
    public Talk channel(ChannelType value) {
        this.channel = value;
        return this;
    }

    /** Returns a specific speech voice; null for the default. */
    public String voice() {
        return voice;
    }

    /** Sets a specific speech voice; null for the default. */
    public Talk voice(String value) {
        this.voice = value;
        return this;
    }

    /** Returns whether the message is kept in the transcript. */
    public boolean record() {
        return record;
    }

    /** Sets whether the message is kept in the transcript. */
    public Talk record(boolean value) {
        this.record = value;
        return this;
    }
}
