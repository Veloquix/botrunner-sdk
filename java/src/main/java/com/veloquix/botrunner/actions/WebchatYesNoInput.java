package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;

/** Web chat: yes and no buttons. */
@JsonTypeName("WebchatYesNoInput")
public final class WebchatYesNoInput extends AllowedInput {
    @JsonProperty("yesLabel")
    private String yesLabel = "Yes";

    @JsonProperty("noLabel")
    private String noLabel = "No";

    /** Creates the webchat yes no input with its default settings. */
    public WebchatYesNoInput() {
    }

    /** Returns the label of the yes button. */
    public String yesLabel() {
        return yesLabel;
    }

    /** Sets the label of the yes button. */
    public WebchatYesNoInput yesLabel(String value) {
        this.yesLabel = value;
        return this;
    }

    /** Returns the label of the no button. */
    public String noLabel() {
        return noLabel;
    }

    /** Sets the label of the no button. */
    public WebchatYesNoInput noLabel(String value) {
        this.noLabel = value;
        return this;
    }
}
