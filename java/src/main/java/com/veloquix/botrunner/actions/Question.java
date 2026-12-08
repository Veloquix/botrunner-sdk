package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.InputMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Asks the person something and waits for an answer. Chain the {@code accept…} and {@code show…} methods
 * to say what a valid answer looks like; the answer arrives as the next event. Only one question can be
 * open at a time, so make it the last action of the turn.
 */
public abstract sealed class Question<T extends Question<T>> extends ConnectionAction<T> permits AskQuestion, AskAudio {
    @JsonProperty("languageCode")
    private String language;

    @JsonProperty("channelType")
    private ChannelType channel = ChannelType.UNKNOWN;

    @JsonProperty("voiceChannelOverrides")
    private VoiceTimeouts voiceTimeouts;

    @JsonProperty("smsChannelOverrides")
    private TextTimeouts smsTimeouts;

    @JsonProperty("chatChannelOverrides")
    private TextTimeouts chatTimeouts;

    @JsonProperty("canRecord")
    private boolean recordQuestion = true;

    @JsonProperty("canRecordResponse")
    private boolean recordAnswer = true;

    @JsonProperty("processOnHangup")
    private boolean processOnHangup;

    @JsonProperty("allowInterruption")
    private boolean allowInterruption = true;

    @JsonProperty("allowOmnichannel")
    private boolean allowOmnichannel;

    @JsonProperty("allowedInputs")
    private final List<AllowedInput> allowedInputs = new ArrayList<>();

    Question(String name) {
        super(name);
    }

    /** Returns the language to use; defaults to the conversation's language. */
    public final String language() {
        return language;
    }

    /** Sets the language to use; defaults to the conversation's language. */
    public final T language(String value) {
        this.language = value;
        return self();
    }

    /** Returns the channel to ask on; defaults to the channel the conversation is happening on. */
    public final ChannelType channel() {
        return channel;
    }

    /** Sets the channel to ask on; defaults to the channel the conversation is happening on. */
    public final T channel(ChannelType value) {
        this.channel = value;
        return self();
    }

    /** Returns whether the question is kept in the transcript. */
    public final boolean recordQuestion() {
        return recordQuestion;
    }

    /** Sets whether the question is kept in the transcript. */
    public final T recordQuestion(boolean value) {
        this.recordQuestion = value;
        return self();
    }

    /** Returns whether the answer is kept in the transcript. */
    public final boolean recordAnswer() {
        return recordAnswer;
    }

    /** Sets whether the answer is kept in the transcript. */
    public final T recordAnswer(boolean value) {
        this.recordAnswer = value;
        return self();
    }

    /** Returns whether what was heard so far is treated as the answer if the caller hangs up mid-answer. */
    public final boolean processOnHangup() {
        return processOnHangup;
    }

    /** Sets whether what was heard so far is treated as the answer if the caller hangs up mid-answer. */
    public final T processOnHangup(boolean value) {
        this.processOnHangup = value;
        return self();
    }

    /** Returns whether the person can start answering before the question has finished playing. */
    public final boolean allowInterruption() {
        return allowInterruption;
    }

    /** Sets whether the person can start answering before the question has finished playing. */
    public final T allowInterruption(boolean value) {
        this.allowInterruption = value;
        return self();
    }

    /** Returns whether the person may answer on a different channel than the one the question was asked on. */
    public final boolean allowOmnichannel() {
        return allowOmnichannel;
    }

    /** Sets whether the person may answer on a different channel than the one the question was asked on. */
    public final T allowOmnichannel(boolean value) {
        this.allowOmnichannel = value;
        return self();
    }

    /** Returns the kinds of answer the question accepts; the list can be changed in place. */
    public final List<AllowedInput> allowedInputs() {
        return allowedInputs;
    }

    /** Accepts a number, spoken or keyed. */
    public final T acceptNumber() {
        return with(new NumericInput());
    }

    /**
     * Accepts a number, spoken or keyed, within the limits you set on the input, e.g.
     * {@code acceptNumber(n -> n.minLength(5).maxLength(5))}. Lengths count digits.
     */
    public final T acceptNumber(Consumer<NumericInput> limits) {
        NumericInput input = new NumericInput();
        limits.accept(input);
        return with(input);
    }

    /** Accepts free text. */
    public final T acceptText() {
        return with(new StringInput());
    }

    /** Accepts free text, limited by length or a regular expression as you set on the input. */
    public final T acceptText(Consumer<StringInput> limits) {
        StringInput input = new StringInput();
        limits.accept(input);
        return with(input);
    }

    /** Accepts a yes or a no. */
    public final T acceptYesNo() {
        return with(new YesNoInput());
    }

    /** Accepts a yes or a no by speech, by keypad, or both, as the mode says. */
    public final T acceptYesNo(InputMode mode) {
        return with(new YesNoInput().mode(mode));
    }

    /** Accepts one option from a menu; each option is a phone key plus the words that also select it. */
    public final T acceptMenu(MenuOption... options) {
        return with(new DtmfInput(options));
    }

    /**
     * Has the answer interpreted for you: set instructions to follow, intents to choose between, entities
     * to extract, or any mix on the input. Arrives as an NlpAnswerReceived event.
     */
    public final T acceptNaturalLanguage(Consumer<NlpInput> settings) {
        NlpInput input = new NlpInput();
        settings.accept(input);
        return with(input);
    }

    /** Lets the person ask for help; arrives as a UserWantsHelp event. */
    public final T allowHelp() {
        other().allowHelp(true);
        return self();
    }

    /** Lets the person say they do not know; arrives as a UserDoesntKnow event. */
    public final T allowDontKnow() {
        other().allowDontKnow(true);
        return self();
    }

    /**
     * Lets the person ask for a moment. BotRunner says {@code onWaitMessage}, waits up to three minutes,
     * then says {@code onWaitEndedMessage}.
     */
    public final T allowWait(String onWaitMessage, String onWaitEndedMessage) {
        return allowWait(onWaitMessage, onWaitEndedMessage, Duration.ofMinutes(3));
    }

    /**
     * Lets the person ask for a moment. BotRunner says {@code onWaitMessage}, waits up to {@code maxWait}
     * (in whole minutes), then says {@code onWaitEndedMessage}.
     */
    public final T allowWait(String onWaitMessage, String onWaitEndedMessage, Duration maxWait) {
        other().allowWait(true)
                .onWaitMessage(onWaitMessage)
                .onWaitEndedMessage(onWaitEndedMessage)
                .maxWaitInMinutes((int) maxWait.toMinutes());
        return self();
    }

    /** Web chat: shows yes and no buttons. */
    public final T showYesNoButtons() {
        return with(new WebchatYesNoInput());
    }

    /** Web chat: shows yes and no buttons with your own labels. */
    public final T showYesNoButtons(String yesLabel, String noLabel) {
        return with(new WebchatYesNoInput().yesLabel(yesLabel).noLabel(noLabel));
    }

    /** Web chat: shows a list of choices; the answer's value is the chosen option's value. */
    public final T showChoices(Choice... choices) {
        return with(new WebchatSelectionInput(choices));
    }

    /** Web chat: shows a date picker. */
    public final T showDatePicker() {
        return with(new WebchatDateInput());
    }

    /** Web chat: shows a date picker limited to a range; either end may be null. */
    public final T showDatePicker(LocalDate minimum, LocalDate maximum) {
        return with(new WebchatDateInput().minimum(minimum).maximum(maximum));
    }

    /** Web chat: shows a time picker. */
    public final T showTimePicker() {
        return with(new WebchatTimeInput());
    }

    /** Web chat: shows a time picker limited to a range; either end may be null. */
    public final T showTimePicker(LocalTime minimum, LocalTime maximum) {
        return with(new WebchatTimeInput().minimum(minimum).maximum(maximum));
    }

    /** Web chat: shows a time picker limited to a range, offering times {@code step} apart. */
    public final T showTimePicker(LocalTime minimum, LocalTime maximum, Duration step) {
        return with(new WebchatTimeInput().minimum(minimum).maximum(maximum).step(step));
    }

    /** Web chat: shows an email field. */
    public final T showEmailField() {
        return with(new WebchatEmailInput());
    }

    /** Web chat: shows a phone number field. */
    public final T showPhoneNumberField() {
        return with(new WebchatPhoneNumberInput());
    }

    /**
     * Web chat: asks the person to phone in, on the bot's own voice line, and keeps the chat open while
     * they do. Pair it with the conversation's {@code expectContacts} so their call joins this conversation.
     */
    public final T showCallIn() {
        return with(new WebchatCallInInput());
    }

    /**
     * Web chat: asks the person to phone in on the given number, with instructions shown beside it, and
     * keeps the chat open while they do. Pair it with the conversation's {@code expectContacts} so their
     * call joins this conversation.
     */
    public final T showCallIn(String numberToCall, String instructions) {
        return with(new WebchatCallInInput().numberToCall(numberToCall).instructions(instructions));
    }

    /** Adds an input you built yourself. */
    public final T with(AllowedInput input) {
        allowedInputs.add(input);
        return self();
    }

    /**
     * Phone: how long to wait in silence before giving up on an answer, and how long a pause ends one.
     * Null keeps the default.
     */
    public final T voiceTimeouts(Duration silence, Duration pause) {
        voiceTimeouts = new VoiceTimeouts(
                silence == null ? null : (int) silence.toMillis(), pause == null ? null : (int) pause.toMillis());
        return self();
    }

    /**
     * Web chat: how long to wait for an answer (zero waits forever) and how long to keep collecting
     * follow-up messages as one answer. Null keeps the default.
     */
    public final T chatTimeouts(Duration silence, Duration pause) {
        chatTimeouts = TextTimeouts.of(silence, pause);
        return self();
    }

    /** Text messages: the same as {@link #chatTimeouts}. */
    public final T smsTimeouts(Duration silence, Duration pause) {
        smsTimeouts = TextTimeouts.of(silence, pause);
        return self();
    }

    private OtherInputs other() {
        for (AllowedInput input : allowedInputs) {
            if (input instanceof OtherInputs other) {
                return other;
            }
        }

        OtherInputs other = new OtherInputs();
        allowedInputs.add(other);
        return other;
    }

    private record VoiceTimeouts(
            @JsonProperty("silenceTimeoutInMilliseconds") Integer silence,
            @JsonProperty("segmentationSilenceTimeoutInMilliseconds") Integer pause) {
    }

    private record TextTimeouts(
            @JsonProperty("silenceTimeoutInSeconds") Integer silence,
            @JsonProperty("segmentationSilenceInSeconds") Integer pause) {
        static TextTimeouts of(Duration silence, Duration pause) {
            return new TextTimeouts(
                    silence == null ? null : (int) silence.toSeconds(), pause == null ? null : (int) pause.toSeconds());
        }
    }
}
