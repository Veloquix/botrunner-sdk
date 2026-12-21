package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** One kind of answer a question accepts. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
public abstract sealed class AllowedInput permits NumericInput, StringInput, YesNoInput, DTMFInput, OtherInputs, NLPInput,
        WebchatYesNoInput, WebchatSelectionInput, WebchatDateInput, WebchatTimeInput, WebchatEmailInput,
        WebchatPhoneNumberInput, WebchatCallInInput {
    /** Creates the input. */
    AllowedInput() {
    }
}
