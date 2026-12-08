package com.veloquix.botrunner.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.veloquix.botrunner.Channels;
import com.veloquix.botrunner.Connection;
import com.veloquix.botrunner.CustomerHistory;
import com.veloquix.botrunner.TranscriptLine;
import com.veloquix.botrunner.events.BotEvent;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The body of a webhook call from BotRunner. */
public record WebhookRequest(
        UUID conversationId,
        UUID connectionId,
        Channels currentChannels,
        Connection primaryConnection,
        Connection secondaryConnection,
        Map<String, WireVariable> variables,
        List<TranscriptLine> transcript,
        @JsonProperty("isActive") boolean active,
        List<String> tags,
        String lastAction,
        BotEvent state,
        String botRunnerUrl,
        List<String> secretNames,
        String secretKey,
        List<String> files,
        CustomerHistory customerHistory) {
}
