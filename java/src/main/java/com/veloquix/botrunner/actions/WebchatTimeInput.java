package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.Duration;
import java.time.LocalTime;

/** Web chat: a time picker. */
@JsonTypeName("WebchatTimeInput")
public final class WebchatTimeInput extends AllowedInput {
    @JsonProperty("minimum")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime minimum;

    @JsonProperty("maximum")
    @JsonFormat(pattern = "HH:mm:ss")
    private LocalTime maximum;

    @JsonProperty("stepSeconds")
    private int step = 60;

    /** Creates the webchat time input with its default settings. */
    public WebchatTimeInput() {
    }

    /** Returns the earliest time that can be picked; null for no limit. */
    public LocalTime minimum() {
        return minimum;
    }

    /** Sets the earliest time that can be picked; null for no limit. */
    public WebchatTimeInput minimum(LocalTime value) {
        this.minimum = value;
        return this;
    }

    /** Returns the latest time that can be picked; null for no limit. */
    public LocalTime maximum() {
        return maximum;
    }

    /** Sets the latest time that can be picked; null for no limit. */
    public WebchatTimeInput maximum(LocalTime value) {
        this.maximum = value;
        return this;
    }

    /** Returns the gap between the times offered. */
    public Duration step() {
        return Duration.ofSeconds(step);
    }

    /** Sets the gap between the times offered, in whole seconds. */
    public WebchatTimeInput step(Duration value) {
        this.step = (int) value.toSeconds();
        return this;
    }
}
