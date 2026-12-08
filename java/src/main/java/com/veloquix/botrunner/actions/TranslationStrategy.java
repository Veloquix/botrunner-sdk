package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * Each person hears the other translated into their own language, with the original voice kept quietly
 * underneath. Phone calls only.
 */
@JsonTypeName("TranslationConversationStrategy")
public final class TranslationStrategy extends ConversationStrategy {
    @JsonProperty("userLanguage")
    private String userLanguage;

    @JsonProperty("agentLanguage")
    private final String agentLanguage;

    @JsonProperty("userVoice")
    private String userVoice;

    @JsonProperty("agentVoice")
    private String agentVoice;

    @JsonProperty("originalVoiceLevel")
    private double originalVoiceLevel = 0.2;

    @JsonProperty("reportUtterances")
    private boolean reportUtterances;

    @JsonProperty("maxWordsPerBatch")
    private int maxWordsPerBatch = 14;

    @JsonProperty("sensitive")
    private boolean sensitive;

    /** Creates the translation strategy from its agent language. */
    public TranslationStrategy(String agentLanguage) {
        this.agentLanguage = agentLanguage;
    }

    /** Returns the caller's language; defaults to the conversation's language. */
    public String userLanguage() {
        return userLanguage;
    }

    /** Sets the caller's language; defaults to the conversation's language. */
    public TranslationStrategy userLanguage(String value) {
        this.userLanguage = value;
        return this;
    }

    /** Returns the agent's language. */
    public String agentLanguage() {
        return agentLanguage;
    }

    /** Returns the voice that speaks to the caller; defaults by language. */
    public String userVoice() {
        return userVoice;
    }

    /** Sets the voice that speaks to the caller; defaults by language. */
    public TranslationStrategy userVoice(String value) {
        this.userVoice = value;
        return this;
    }

    /** Returns the voice that speaks to the agent; defaults by language. */
    public String agentVoice() {
        return agentVoice;
    }

    /** Sets the voice that speaks to the agent; defaults by language. */
    public TranslationStrategy agentVoice(String value) {
        this.agentVoice = value;
        return this;
    }

    /** Returns how loud the original voice is under the translation, from 0 (muted) to 1. */
    public double originalVoiceLevel() {
        return originalVoiceLevel;
    }

    /** Sets how loud the original voice is under the translation, from 0 (muted) to 1. */
    public TranslationStrategy originalVoiceLevel(double value) {
        this.originalVoiceLevel = value;
        return this;
    }

    /** Returns whether an UtteranceTranslated event is also sent for every relayed utterance. */
    public boolean reportUtterances() {
        return reportUtterances;
    }

    /** Sets whether an UtteranceTranslated event is also sent for every relayed utterance. */
    public TranslationStrategy reportUtterances(boolean value) {
        this.reportUtterances = value;
        return this;
    }

    /**
     * Returns the number of words after which translation starts instead of waiting for a pause; zero
     * waits.
     */
    public int maxWordsPerBatch() {
        return maxWordsPerBatch;
    }

    /**
     * Sets the number of words after which translation starts instead of waiting for a pause; zero
     * waits.
     */
    public TranslationStrategy maxWordsPerBatch(int value) {
        this.maxWordsPerBatch = value;
        return this;
    }

    /** Returns whether the call may involve sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the call may involve sensitive information. */
    public TranslationStrategy sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }
}
