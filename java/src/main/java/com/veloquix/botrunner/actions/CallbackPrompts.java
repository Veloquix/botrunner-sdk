package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The wording of BotRunner's own callback offer. Null members keep the defaults. {@code {minutes}} is
 * replaced with the estimated wait and {@code {number}} with the callback number.
 */
public final class CallbackPrompts {
    @JsonProperty("offer")
    private String offer;

    @JsonProperty("confirmNumber")
    private String confirmNumber;

    @JsonProperty("enterNumber")
    private String enterNumber;

    @JsonProperty("scheduled")
    private String scheduled;

    @JsonProperty("stayOnTheLine")
    private String stayOnTheLine;

    @JsonProperty("unavailable")
    private String unavailable;

    @JsonProperty("connecting")
    private String connecting;

    /** Creates the callback prompts with its default settings. */
    public CallbackPrompts() {
    }

    /** Returns the wording that asks whether the caller would like a callback. */
    public String offer() {
        return offer;
    }

    /** Sets the wording that asks whether the caller would like a callback. */
    public CallbackPrompts offer(String value) {
        this.offer = value;
        return this;
    }

    /** Returns the wording that asks whether the number they are calling from is the right one. */
    public String confirmNumber() {
        return confirmNumber;
    }

    /** Sets the wording that asks whether the number they are calling from is the right one. */
    public CallbackPrompts confirmNumber(String value) {
        this.confirmNumber = value;
        return this;
    }

    /** Returns the wording that asks which number to call back. */
    public String enterNumber() {
        return enterNumber;
    }

    /** Sets the wording that asks which number to call back. */
    public CallbackPrompts enterNumber(String value) {
        this.enterNumber = value;
        return this;
    }

    /** Returns what is said before hanging up once the callback is scheduled. */
    public String scheduled() {
        return scheduled;
    }

    /** Sets what is said before hanging up once the callback is scheduled. */
    public CallbackPrompts scheduled(String value) {
        this.scheduled = value;
        return this;
    }

    /** Returns what is said after a no or no usable answer. */
    public String stayOnTheLine() {
        return stayOnTheLine;
    }

    /** Sets what is said after a no or no usable answer. */
    public CallbackPrompts stayOnTheLine(String value) {
        this.stayOnTheLine = value;
        return this;
    }

    /** Returns what is said when a callback turns out not to be available. */
    public String unavailable() {
        return unavailable;
    }

    /** Sets what is said when a callback turns out not to be available. */
    public CallbackPrompts unavailable(String value) {
        this.unavailable = value;
        return this;
    }

    /** Returns what is said when the person answers the callback. */
    public String connecting() {
        return connecting;
    }

    /** Sets what is said when the person answers the callback. */
    public CallbackPrompts connecting(String value) {
        this.connecting = value;
        return this;
    }
}
