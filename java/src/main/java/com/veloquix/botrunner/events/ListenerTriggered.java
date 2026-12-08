package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import java.util.UUID;

/**
 * A background listener heard one of its triggers. {@code keyword} is the keyword that matched, for
 * a keyword trigger; {@code key} the key pressed, for a keypad trigger; {@code text} what the
 * person said around the trigger; {@code interruptedStep} is true when the step that was running
 * was cut short for this.
 */
public record ListenerTriggered(
        String type,
        UUID connectionId,
        ChannelType channel,
        String listenerName,
        String triggerName,
        String keyword,
        String key,
        String text,
        boolean interruptedStep) implements BotEvent {
}
