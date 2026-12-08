package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What an LLM chat is for. You describe the job; BotRunner writes the actual prompt. Use {@link
 * PromptFile} to keep the description in a file attached to the application instead.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonTypeName("SystemPrompt")
public sealed class Prompt permits PromptFile {
    @JsonProperty("topic")
    private String topic;

    @JsonProperty("role")
    private String role;

    @JsonProperty("documentation")
    private Documentation documentation;

    @JsonProperty("allowedTools")
    private List<Tool> tools = new ArrayList<>();

    @JsonProperty("expectedOutcomes")
    private List<ExpectedOutcome> outcomes = new ArrayList<>();

    @JsonProperty("providedProperties")
    private List<Field> properties = new ArrayList<>();

    @JsonProperty("maxSeconds")
    private int maxDuration = 35;

    @JsonProperty("maxTotalRounds")
    private int maxTotalRounds = 12;

    @JsonProperty("maxInteractiveRounds")
    private int maxInteractiveRounds = 5;

    /** Creates the prompt with its default settings. */
    public Prompt() {
    }

    /** Returns what the model is trying to get done for the person. */
    public String topic() {
        return topic;
    }

    /** Sets what the model is trying to get done for the person. */
    public Prompt topic(String value) {
        this.topic = value;
        return this;
    }

    /** Returns how the model should behave while doing it. */
    public String role() {
        return role;
    }

    /** Sets how the model should behave while doing it. */
    public Prompt role(String value) {
        this.role = value;
        return this;
    }

    /** Returns the reference material the model can draw on. */
    public Documentation documentation() {
        return documentation;
    }

    /** Sets the reference material the model can draw on. */
    public Prompt documentation(Documentation value) {
        this.documentation = value;
        return this;
    }

    /** Returns the tools the model may use; the list can be changed in place. */
    public List<Tool> tools() {
        return tools;
    }

    /** Sets the tools the model may use. */
    public Prompt tools(Tool... values) {
        this.tools = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /**
     * Returns the ways the chat can finish; the model picks one and fills in its data; the list can be
     * changed in place.
     */
    public List<ExpectedOutcome> outcomes() {
        return outcomes;
    }

    /** Sets the ways the chat can finish; the model picks one and fills in its data. */
    public Prompt outcomes(ExpectedOutcome... values) {
        this.outcomes = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the facts about this conversation to hand to the model; the list can be changed in place. */
    public List<Field> properties() {
        return properties;
    }

    /** Sets the facts about this conversation to hand to the model. */
    public Prompt properties(Field... values) {
        this.properties = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the longest the model may take. */
    public Duration maxDuration() {
        return Duration.ofSeconds(maxDuration);
    }

    /** Sets the longest the model may take, in whole seconds. */
    public Prompt maxDuration(Duration value) {
        this.maxDuration = (int) value.toSeconds();
        return this;
    }

    /** Returns the most rounds the model may take in total. */
    public int maxTotalRounds() {
        return maxTotalRounds;
    }

    /** Sets the most rounds the model may take in total. */
    public Prompt maxTotalRounds(int value) {
        this.maxTotalRounds = value;
        return this;
    }

    /** Returns the most rounds in which the model may talk with the person. */
    public int maxInteractiveRounds() {
        return maxInteractiveRounds;
    }

    /** Sets the most rounds in which the model may talk with the person. */
    public Prompt maxInteractiveRounds(int value) {
        this.maxInteractiveRounds = value;
        return this;
    }

    /** Sets the reference material the model can draw on, written inline. */
    public Prompt documentation(String text) {
        return documentation(new Documentation(text));
    }
}
