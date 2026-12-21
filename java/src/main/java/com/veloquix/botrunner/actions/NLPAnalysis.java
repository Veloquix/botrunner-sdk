package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Interprets text you already have, without saying anything: follow instructions, pick an intent,
 * extract entities, or any mix. The result arrives as an NLPAnalysisComplete event.
 */
@JsonTypeName("NLPAnalysis")
public final class NLPAnalysis extends ConnectionAction<NLPAnalysis> {
    @JsonProperty("text")
    private final String text;

    @JsonProperty("instructions")
    private String instructions;

    @JsonProperty("intents")
    private List<NLPIntent> intents = new ArrayList<>();

    @JsonProperty("entities")
    private List<NLPEntity> entities = new ArrayList<>();

    @JsonProperty("sensitive")
    private boolean sensitive;

    /** Creates the NLP analysis from its name and text. */
    public NLPAnalysis(String name, String text) {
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
    public NLPAnalysis instructions(String value) {
        this.instructions = value;
        return this;
    }

    /** Returns the intents to choose between; the list can be changed in place. */
    public List<NLPIntent> intents() {
        return intents;
    }

    /** Sets the intents to choose between. */
    public NLPAnalysis intents(NLPIntent... values) {
        this.intents = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the entities to extract; the list can be changed in place. */
    public List<NLPEntity> entities() {
        return entities;
    }

    /** Sets the entities to extract. */
    public NLPAnalysis entities(NLPEntity... values) {
        this.entities = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns whether the text may involve sensitive information. */
    public boolean sensitive() {
        return sensitive;
    }

    /** Sets whether the text may involve sensitive information. */
    public NLPAnalysis sensitive(boolean value) {
        this.sensitive = value;
        return this;
    }
}
