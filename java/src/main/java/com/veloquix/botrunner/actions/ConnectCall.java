package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.internal.WellKnown;
import java.time.Duration;
import java.util.UUID;

/**
 * Puts the caller through to someone in one request. BotRunner rings them, plays the caller a ring
 * while it does, joins the two when someone answers, and sends a single ConnectCallFinished event
 * saying how it went. No Ready, ConnectionMade or ConnectionsJoined event arrives while it runs, and
 * once the two are joined either of them hanging up ends the conversation. Ring a skill by name or id,
 * or one destination with {@link #to(String)}.
 */
@JsonTypeName("ConnectCall")
public final class ConnectCall extends BotAction {
    @JsonProperty("skillName")
    private String skillName;

    @JsonProperty("skillIdentifier")
    private UUID skillId = WellKnown.EMPTY_ID;

    @JsonProperty("to")
    private String to;

    @JsonProperty("timeout")
    private int timeout = 30;

    @JsonProperty("politeHangup")
    private String politeHangup;

    /** Creates the connect call from its name. */
    public ConnectCall(String name) {
        super(name);
    }

    /** Returns the {@link #to(String)} that rings one agent's app, whatever their presence says. */
    public static String agent(UUID agentId) {
        return "agent/" + agentId;
    }

    /** Returns the {@link #to(String)} that calls one of the account's locations at its verified number. */
    public static String location(UUID locationId) {
        return "location/" + locationId;
    }

    /** Returns the skill to ring, matched without regard to case; ignored when the id is set. */
    public String skillName() {
        return skillName;
    }

    /** Sets the skill to ring, matched without regard to case; ignored when the id is set. */
    public ConnectCall skillName(String value) {
        this.skillName = value;
        return this;
    }

    /** Returns the skill's id. */
    public UUID skillId() {
        return skillId;
    }

    /** Sets the skill's id. */
    public ConnectCall skillId(UUID value) {
        this.skillId = value;
        return this;
    }

    /**
     * Returns the one destination to ring when no skill is named: an agent ({@link #agent(UUID)}), one of
     * the account's locations ({@link #location(UUID)}), or a phone number.
     */
    public String to() {
        return to;
    }

    /**
     * Sets the one destination to ring when no skill is named: an agent ({@link #agent(UUID)}), one of the
     * account's locations ({@link #location(UUID)}), or a phone number. An agent sees the caller's number;
     * a location or a number sees the number the caller dialed.
     */
    public ConnectCall to(String value) {
        this.to = value;
        return this;
    }

    /** Returns how long to ring. */
    public Duration timeout() {
        return Duration.ofSeconds(timeout);
    }

    /** Sets how long to ring, in whole seconds. An agent's app can take 15 seconds to wake before it rings. */
    public ConnectCall timeout(Duration value) {
        this.timeout = (int) value.toSeconds();
        return this;
    }

    /** Returns what to say to whoever answers after the caller has hung up; null stops the ring instead. */
    public String politeHangup() {
        return politeHangup;
    }

    /**
     * Sets what to say to whoever answers after the caller has hung up. Left unset, a caller hanging up
     * stops the ring. Set, the ring carries on: whoever answers hears this and is hung up on, and only
     * then does ConnectCallFinished arrive, as CallerHungUp.
     */
    public ConnectCall politeHangup(String value) {
        this.politeHangup = value;
        return this;
    }
}
