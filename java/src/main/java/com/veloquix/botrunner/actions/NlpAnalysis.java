package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Interprets text you already have, without saying anything: follow instructions, pick an intent,
 * extract entities, or any mix. The result arrives as an NlpAnalysisComplete event.
 */
@JsonTypeName("NLPAnalysis")
public final class NlpAnalysis extends ConnectionAction<NlpAnalysis> {
    @JsonProperty("text")
    private final String text;

    @JsonProperty("instructions")
    private String instructions;

    @JsonProperty("intents")
    private List<NlpIntent> intents = new ArrayList<>();

    @JsonProperty("entities")
    private List<NlpEntity> entities = new ArrayList<>();

    @JsonProperty("sensitive")
    private boolean sensitive;

    /** Creates the nlp analysis from its name and text. */
    public NlpAnalysis(String name, String text) {
        super(name);
        this.text = text;
    }

    /** Returns the text to interpret. */
    public String text() {
        return text;
    }

    /** Returns what you want to learn about the text, in plain language. */
    public String instructions() {
        return instructions;
    }

    /** Sets what you want to learn about the text, in plain language. */
    public NlpAnalysis instructions(String value) {
        this.instructions = value;
        return this;
    }

    /** Returns the intents to choose between; the list can be changed in place. */
    public List<NlpIntent> intents() {
        return intents;
    }

    /** Sets the intents to choose between. */
    public NlpAnalysis intents(NlpIntent... values) {
        this.intents = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the entities to extract; the list can be changed in place. */
    public List<NlpEntity> entities() {
        return entities;
    }

    /** Sets the entities to extract. */
    public NlpAnalysis entities(NlpEntity... values) {
        this.entities = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns whether the text may involve sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the text may involve sensitive information. */
    public NlpAnalysis sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }
}
