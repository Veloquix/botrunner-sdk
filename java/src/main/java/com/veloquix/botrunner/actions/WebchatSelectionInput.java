package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Web chat: a list of choices. */
@JsonTypeName("WebchatSelectionInput")
public final class WebchatSelectionInput extends AllowedInput {
    @JsonProperty("options")
    private List<Choice> options;

    /** Creates the webchat selection input from its options. */
    public WebchatSelectionInput(Choice... options) {
        this.options = new ArrayList<>(Arrays.asList(options));
    }

    /** Returns the choices shown; the list can be changed in place. */
    public List<Choice> options() {
        return options;
    }
}
