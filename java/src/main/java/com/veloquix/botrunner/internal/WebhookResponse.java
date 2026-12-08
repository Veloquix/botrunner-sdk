package com.veloquix.botrunner.internal;

import com.veloquix.botrunner.actions.BotAction;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The body the bot answers a webhook call with. */
public record WebhookResponse(UUID conversationId, List<BotAction> actions, List<Map<String, Object>> dataUpdates) {
}
