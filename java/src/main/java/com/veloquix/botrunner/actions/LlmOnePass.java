package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/**
 * One input, one answer, no conversation: the model never speaks to the person. It may call tools and
 * then returns one of the expected outcomes as an LlmComplete event. Good for a judgement call inside a
 * scripted bot.
 */
@JsonTypeName("LLMOnePass")
public final class LlmOnePass extends ConnectionAction<LlmOnePass> {
    @JsonProperty("chatName")
    private String chatName = "";

    @JsonProperty("systemPrompt")
    private final Prompt prompt;

    @JsonProperty("input")
    private final String input;

    @JsonProperty("maxRounds")
    private int maxRounds = 3;

    @JsonProperty("sensitive")
    private boolean sensitive;

    /** Creates the llm one pass from its name, prompt and input. */
    public LlmOnePass(String name, Prompt prompt, String input) {
        super(name);
        this.prompt = prompt;
        this.input = input;
    }

    /** Returns the name that identifies the run in later events; defaults to the action name. */
    public String chatName() {
        return chatName;
    }

    /** Sets the name that identifies the run in later events; defaults to the action name. */
    public LlmOnePass chatName(String value) {
        this.chatName = value;
        return this;
    }

    /** Returns what the run is for. */
    public Prompt prompt() {
        return prompt;
    }

    /** Returns the text to process. */
    public String input() {
        return input;
    }

    /** Returns the most tool rounds before the run is failed. */
    public int maxRounds() {
        return maxRounds;
    }

    /** Sets the most tool rounds before the run is failed. */
    public LlmOnePass maxRounds(int value) {
        this.maxRounds = value;
        return this;
    }

    /** Returns whether the run may involve sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the run may involve sensitive information. */
    public LlmOnePass sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }
}
