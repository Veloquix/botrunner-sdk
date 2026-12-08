package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.CloseStrategy;
import java.time.Duration;
import java.util.UUID;

/**
 * Puts the caller in a call queue and holds them there. QueueEntered follows straight away, QueueUpdate
 * on your cadence, then QueueConnected when an agent answers or QueueLeft when the wait ends without
 * one. Play hold audio or say something on each update.
 */
@JsonTypeName("EnterQueue")
public final class EnterQueue extends BotAction {
    @JsonProperty("queueId")
    private final UUID queueId;

    @JsonProperty("updateEverySeconds")
    private int updateEvery = 60;

    @JsonProperty("giveUpWhenNobodyOnShiftSeconds")
    private int giveUpWhenNobodyOnShift = 60;

    @JsonProperty("closeStrategy")
    private CloseStrategy closeStrategy = CloseStrategy.END_ON_HANGUP;

    @JsonProperty("offerCallback")
    private boolean offerCallback;

    @JsonProperty("callbackPrompts")
    private CallbackPrompts callbackPrompts;

    /** Creates the enter queue from its name and queue id. */
    public EnterQueue(String name, UUID queueId) {
        super(name);
        this.queueId = queueId;
    }

    /** Returns the queue's id. */
    public UUID queueId() {
        return queueId;
    }

    /** Returns the time between QueueUpdate events; zero for none. */
    public Duration updateEvery() {
        return Duration.ofSeconds(updateEvery);
    }

    /** Sets the time between QueueUpdate events; zero for none, in whole seconds. */
    public EnterQueue updateEvery(Duration value) {
        this.updateEvery = (int) value.toSeconds();
        return this;
    }

    /** Returns how long nobody may be on shift to serve the queue before the caller leaves it. */
    public Duration giveUpWhenNobodyOnShift() {
        return Duration.ofSeconds(giveUpWhenNobodyOnShift);
    }

    /**
     * Sets how long nobody may be on shift to serve the queue before the caller leaves it, in whole
     * seconds.
     */
    public EnterQueue giveUpWhenNobodyOnShift(Duration value) {
        this.giveUpWhenNobodyOnShift = (int) value.toSeconds();
        return this;
    }

    /** Returns what happens when one side hangs up after the agent is connected. */
    public CloseStrategy closeStrategy() {
        return closeStrategy;
    }

    /** Sets what happens when one side hangs up after the agent is connected. */
    public EnterQueue closeStrategy(CloseStrategy value) {
        this.closeStrategy = value;
        return this;
    }

    /**
     * Returns whether BotRunner offers the caller a callback itself when the queue has one to offer,
     * and handles the whole exchange; you then only hear about it through a QueueCallbackScheduled
     * event.
     */
    public boolean offerCallback() {
        return offerCallback;
    }

    /**
     * Sets whether BotRunner offers the caller a callback itself when the queue has one to offer, and
     * handles the whole exchange; you then only hear about it through a QueueCallbackScheduled event.
     */
    public EnterQueue offerCallback(boolean value) {
        this.offerCallback = value;
        return this;
    }

    /** Returns the rewording of BotRunner's callback offer; only used when it makes the offer. */
    public CallbackPrompts callbackPrompts() {
        return callbackPrompts;
    }

    /** Sets the rewording of BotRunner's callback offer; only used when it makes the offer. */
    public EnterQueue callbackPrompts(CallbackPrompts value) {
        this.callbackPrompts = value;
        return this;
    }
}
