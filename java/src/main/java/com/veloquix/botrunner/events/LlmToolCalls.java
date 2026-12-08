package com.veloquix.botrunner.events;

import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.internal.Defaults;
import java.util.List;
import java.util.UUID;

/**
 * The model wants your functions run before it continues. Run them and answer with an
 * LlmToolResults action naming the same chat; the chat is paused until you do.
 */
public record LlmToolCalls(
        String type,
        UUID connectionId,
        ChannelType channel,
        String chatName,
        List<ToolCall> calls) implements BotEvent {
    /** Replaces members BotRunner left out with their empty values. */
    public LlmToolCalls {
        calls = Defaults.list(calls);
    }
}
