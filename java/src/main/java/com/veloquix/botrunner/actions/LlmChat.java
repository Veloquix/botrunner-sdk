package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.ChannelType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Hands a stretch of the conversation to a language model. The model talks with the person, may call
 * the tools in the prompt (LlmToolCalls events, answered with {@link LlmToolResults}), and finishes
 * with an LlmComplete event carrying one of the expected outcomes. Include a {@link RequestInput} tool
 * so the model can converse.
 */
@JsonTypeName("LLMHandling")
public final class LlmChat extends ConnectionAction<LlmChat> {
    @JsonProperty("chatName")
    private String chatName = "";

    @JsonProperty("channelType")
    private ChannelType channel = ChannelType.UNKNOWN;

    @JsonProperty("systemPrompt")
    private final Prompt prompt;

    @JsonProperty("initialMessage")
    private String initialMessage;

    @JsonProperty("maxRounds")
    private int maxRounds = 5;

    @JsonProperty("sensitive")
    private boolean sensitive;

    @JsonProperty("allowOmnichannel")
    private boolean allowOmnichannel;

    @JsonProperty("regexReplacements")
    private List<Replacement> replacements = new ArrayList<>();

    @JsonProperty("spokenRegexReplacements")
    private List<Replacement> spokenReplacements = new ArrayList<>();

    @JsonProperty("voice")
    private String voice = "";

    /** Creates the llm chat from its name and prompt. */
    public LlmChat(String name, Prompt prompt) {
        super(name);
        this.prompt = prompt;
    }

    /** Returns the name that identifies the chat in later events; defaults to the action name. */
    public String chatName() {
        return chatName;
    }

    /** Sets the name that identifies the chat in later events; defaults to the action name. */
    public LlmChat chatName(String value) {
        this.chatName = value;
        return this;
    }

    /** Returns the channel to use; defaults to the channel the conversation is happening on. */
    public ChannelType channel() {
        return channel;
    }

    /** Sets the channel to use; defaults to the channel the conversation is happening on. */
    public LlmChat channel(ChannelType value) {
        this.channel = value;
        return this;
    }

    /** Returns what the chat is for. */
    public Prompt prompt() {
        return prompt;
    }

    /** Returns the person's words that start the chat, typically the answer that led you here. */
    public String initialMessage() {
        return initialMessage;
    }

    /** Sets the person's words that start the chat, typically the answer that led you here. */
    public LlmChat initialMessage(String value) {
        this.initialMessage = value;
        return this;
    }

    /** Returns the most turns the model may take before the chat is failed. */
    public int maxRounds() {
        return maxRounds;
    }

    /** Sets the most turns the model may take before the chat is failed. */
    public LlmChat maxRounds(int value) {
        this.maxRounds = value;
        return this;
    }

    /** Returns whether the chat may involve sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the chat may involve sensitive information. */
    public LlmChat sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }

    /** Returns whether the person may answer the model on a different channel. */
    public boolean allowOmnichannel() {
        return allowOmnichannel;
    }

    /** Sets whether the person may answer the model on a different channel. */
    public LlmChat allowOmnichannel(boolean value) {
        this.allowOmnichannel = value;
        return this;
    }

    /** Returns the substitutions applied to everything the model says; the list can be changed in place. */
    public List<Replacement> replacements() {
        return replacements;
    }

    /** Sets the substitutions applied to everything the model says. */
    public LlmChat replacements(Replacement... values) {
        this.replacements = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /**
     * Returns the substitutions applied to speech only, never to chat text or the transcript; the list
     * can be changed in place.
     */
    public List<Replacement> spokenReplacements() {
        return spokenReplacements;
    }

    /** Sets the substitutions applied to speech only, never to chat text or the transcript. */
    public LlmChat spokenReplacements(Replacement... values) {
        this.spokenReplacements = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns a specific speech voice; empty for the default. */
    public String voice() {
        return voice;
    }

    /** Sets a specific speech voice; empty for the default. */
    public LlmChat voice(String value) {
        this.voice = value;
        return this;
    }
}
