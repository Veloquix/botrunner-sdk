package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** A question asked in words. */
@JsonTypeName("AskQuestion")
public final class AskQuestion extends Question<AskQuestion> {
    @JsonProperty("message")
    private final String message;

    @JsonProperty("spokenMessage")
    private String spokenMessage;

    @JsonProperty("usesSSML")
    private boolean usesSsml;

    @JsonProperty("voice")
    private String voice;

    @JsonProperty("sensitive")
    private boolean sensitive;

    /** Creates the ask question from its name and message. */
    public AskQuestion(String name, String message) {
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
    public AskQuestion spokenMessage(String value) {
        this.spokenMessage = value;
        return this;
    }

    /** Returns whether the wording is SSML. */
    public boolean usesSsml() {
        return usesSsml;
    }

    /** Sets whether the wording is SSML. */
    public AskQuestion usesSsml(boolean value) {
        this.usesSsml = value;
        return this;
    }

    /** Returns a specific speech voice; null for the default. */
    public String voice() {
        return voice;
    }

    /** Sets a specific speech voice; null for the default. */
    public AskQuestion voice(String value) {
        this.voice = value;
        return this;
    }

    /** Returns whether the answer is expected to contain sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the answer is expected to contain sensitive information. */
    public AskQuestion sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }
}
