package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** An outcome's data as a piece of text. */
@JsonTypeName("StringOutcomeData")
public final class TextOutcomeData extends OutcomeData {
    @JsonProperty("howToPopulate")
    private String howToPopulate;

    /** Creates the text outcome data with its default settings. */
    public TextOutcomeData() {
    }

    /** Returns the instruction that tells the model what to put in the text. */
    public String howToPopulate() {
        return howToPopulate;
    }

    /** Sets the instruction that tells the model what to put in the text. */
    public TextOutcomeData howToPopulate(String value) {
        this.howToPopulate = value;
        return this;
    }
}
