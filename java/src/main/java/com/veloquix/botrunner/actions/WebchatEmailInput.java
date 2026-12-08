package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Web chat: an email field. */
@JsonTypeName("WebchatEmailInput")
public final class WebchatEmailInput extends AllowedInput {
    /** Creates the webchat email input with its default settings. */
    public WebchatEmailInput() {
    }
}
