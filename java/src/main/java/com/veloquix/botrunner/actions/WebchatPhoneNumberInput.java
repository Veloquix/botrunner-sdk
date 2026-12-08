package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeName;

/** Web chat: a phone number field. */
@JsonTypeName("WebchatPhoneNumberInput")
public final class WebchatPhoneNumberInput extends AllowedInput {
    /** Creates the webchat phone number input with its default settings. */
    public WebchatPhoneNumberInput() {
    }
}
