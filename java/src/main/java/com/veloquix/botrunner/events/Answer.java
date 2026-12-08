package com.veloquix.botrunner.events;

import java.time.OffsetDateTime;
import java.util.List;

/** The person answered a question. The concrete type says how the answer was read. */
public sealed interface Answer extends BotEvent permits
        NumericAnswerReceived, StringAnswerReceived, YesNoAnswerReceived, DtmfAnswerReceived,
        NlpAnswerReceived, UserNeedsTime, UserIsReady, UserWantsHelp, UserDoesntKnow {
    /** The name of the question this answers. */
    String questionName();

    /** What the person said or typed, before interpretation. */
    String rawText();

    /** Rules the answer broke; empty when it is fully valid. */
    List<ValidationFailure> validationFailures();

    /** True when the answer was keyed on the phone keypad rather than spoken. */
    boolean usedKeypad();

    /** When the answer was given. */
    OffsetDateTime timestamp();
}
