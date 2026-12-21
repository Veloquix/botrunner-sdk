package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Has the answer interpreted for you: instructions to follow, intents to choose between, entities to
 * extract, or any mix.
 */
@JsonTypeName("NLPInput")
public final class NLPInput extends AllowedInput {
    @JsonProperty("instructions")
    private String instructions;

    @JsonProperty("intents")
    private List<NLPIntent> intents = new ArrayList<>();

    @JsonProperty("entities")
    private List<NLPEntity> entities = new ArrayList<>();

    /** Creates the NLP input with its default settings. */
    public NLPInput() {
    }

    /** Returns what you want to learn from the answer, in plain language. */
    public String instructions() {
        return instructions;
    }

    /** Sets what you want to learn from the answer, in plain language. */
    public NLPInput instructions(String value) {
        this.instructions = value;
        return this;
    }

    /** Returns the intents to choose between; the list can be changed in place. */
    public List<NLPIntent> intents() {
        return intents;
    }

    /** Sets the intents to choose between. */
    public NLPInput intents(NLPIntent... values) {
        this.intents = new ArrayList<>(Arrays.asList(values));
        return this;
    }

    /** Returns the entities to extract; the list can be changed in place. */
    public List<NLPEntity> entities() {
        return entities;
    }

    /** Sets the entities to extract. */
    public NLPInput entities(NLPEntity... values) {
        this.entities = new ArrayList<>(Arrays.asList(values));
        return this;
    }
}
