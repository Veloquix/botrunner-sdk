package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.LocalDate;

/** Web chat: a date picker. */
@JsonTypeName("WebchatDateInput")
public final class WebchatDateInput extends AllowedInput {
    @JsonProperty("minimum")
    private LocalDate minimum;

    @JsonProperty("maximum")
    private LocalDate maximum;

    /** Creates the webchat date input with its default settings. */
    public WebchatDateInput() {
    }

    /** Returns the earliest date that can be picked; null for no limit. */
    public LocalDate minimum() {
        return minimum;
    }

    /** Sets the earliest date that can be picked; null for no limit. */
    public WebchatDateInput minimum(LocalDate value) {
        this.minimum = value;
        return this;
    }

    /** Returns the latest date that can be picked; null for no limit. */
    public LocalDate maximum() {
        return maximum;
    }

    /** Sets the latest date that can be picked; null for no limit. */
    public WebchatDateInput maximum(LocalDate value) {
        this.maximum = value;
        return this;
    }
}
