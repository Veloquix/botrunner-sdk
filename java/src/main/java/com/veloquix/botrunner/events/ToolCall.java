package com.veloquix.botrunner.events;

import com.veloquix.botrunner.internal.Defaults;
import java.util.Map;

/**
 * One function the model wants run; {@code parameters} holds the values the model chose, by
 * parameter name.
 */
public record ToolCall(
        String name,
        Map<String, String> parameters) {
    /** Replaces members BotRunner left out with their empty values. */
    public ToolCall {
        parameters = Defaults.map(parameters);
    }
}
