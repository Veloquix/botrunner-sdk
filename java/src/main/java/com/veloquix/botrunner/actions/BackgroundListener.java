package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Listens in the background on a call while other things happen, and sends a ListenerTriggered event
 * when a trigger matches. A listener lives until stopped, until it fires with stop-on-trigger set, or
 * until the connection ends.
 */
@JsonTypeName("BackgroundListener")
public final class BackgroundListener extends ConnectionAction<BackgroundListener> {
    @JsonProperty("languageCode")
    private String language;

    @JsonProperty("triggers")
    private List<Trigger> triggers;

    @JsonProperty("stopListeningOnTrigger")
    private boolean stopOnTrigger;

    @JsonProperty("interruptCurrentStep")
    private boolean interruptCurrentStep = true;

    /** Creates the background listener from its name and triggers. */
    public BackgroundListener(String name, Trigger... triggers) {
        super(name);
        this.triggers = new ArrayList<>(Arrays.asList(triggers));
    }

    /** Returns the language of the speech to recognize; defaults to the conversation's language. */
    public String language() {
        return language;
    }

    /** Sets the language of the speech to recognize; defaults to the conversation's language. */
    public BackgroundListener language(String value) {
        this.language = value;
        return this;
    }

    /** Returns what the listener waits for; the list can be changed in place. */
    public List<Trigger> triggers() {
        return triggers;
    }

    /** Returns whether the listener stops once a trigger fires. */
    public boolean stopOnTrigger() {
        return stopOnTrigger;
    }

    /** Sets whether the listener stops once a trigger fires. */
    public BackgroundListener stopOnTrigger(boolean value) {
        this.stopOnTrigger = value;
        return this;
    }

    /** Returns whether whatever is running on the connection is cut short when a trigger fires. */
    public boolean interruptCurrentStep() {
        return interruptCurrentStep;
    }

    /** Sets whether whatever is running on the connection is cut short when a trigger fires. */
    public BackgroundListener interruptCurrentStep(boolean value) {
        this.interruptCurrentStep = value;
        return this;
    }
}
