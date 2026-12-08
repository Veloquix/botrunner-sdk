package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.veloquix.botrunner.internal.WellKnown;
import java.time.Duration;
import java.util.UUID;

/**
 * Rings every available agent holding a skill and takes the first to answer. Name the skill by id or by
 * name. A ConnectionMade or ConnectionMissed event follows, or the queue events when the queue is used
 * and the skill has one.
 */
@JsonTypeName("DialSkill")
public final class DialSkill extends BotAction {
    @JsonProperty("skillIdentifier")
    private UUID skillId = WellKnown.EMPTY_ID;

    @JsonProperty("skillName")
    private String skillName;

    @JsonProperty("timeout")
    private int timeout = 30;

    @JsonProperty("asOtherConnection")
    private boolean presentCallerNumber = true;

    @JsonProperty("useQueue")
    private boolean useQueue;

    /** Creates the dial skill from its name. */
    public DialSkill(String name) {
        super(name);
    }

    /** Returns the skill's id. */
    public UUID skillId() {
        return skillId;
    }

    /** Sets the skill's id. */
    public DialSkill skillId(UUID value) {
        this.skillId = value;
        return this;
    }

    /** Returns the skill's name, matched without regard to case; ignored when the id is set. */
    public String skillName() {
        return skillName;
    }

    /** Sets the skill's name, matched without regard to case; ignored when the id is set. */
    public DialSkill skillName(String value) {
        this.skillName = value;
        return this;
    }

    /** Returns how long to ring. */
    public Duration timeout() {
        return Duration.ofSeconds(timeout);
    }

    /** Sets how long to ring, in whole seconds. */
    public DialSkill timeout(Duration value) {
        this.timeout = (int) value.toSeconds();
        return this;
    }

    /** Returns whether the original caller's number is shown to the agent instead of the bot's. */
    public boolean presentCallerNumber() {
        return presentCallerNumber;
    }

    /** Sets whether the original caller's number is shown to the agent instead of the bot's. */
    public DialSkill presentCallerNumber(boolean value) {
        this.presentCallerNumber = value;
        return this;
    }

    /** Returns whether the caller waits in the skill's queue when it has one. */
    public boolean useQueue() {
        return useQueue;
    }

    /** Sets whether the caller waits in the skill's queue when it has one. */
    public DialSkill useQueue(boolean value) {
        this.useQueue = value;
        return this;
    }
}
