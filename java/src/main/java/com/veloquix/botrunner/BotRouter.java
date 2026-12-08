package com.veloquix.botrunner;

import com.veloquix.botrunner.events.BotEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A handler that sends each turn to the function registered for it, so a larger bot does not become
 * one long switch. Routes are tried in this order: by event type, the start of a conversation, by the
 * name of the last action, then the fallback.
 */
public class BotRouter implements BotHandler {
    private final List<EventRoute> byEvent = new ArrayList<>();
    private final Map<String, BotHandler> byAction = new HashMap<>();
    private BotHandler start;
    private BotHandler fallback;

    /** Creates a router with no routes. */
    public BotRouter() {
    }

    /** Handles the first turn of a conversation, before any action has run. */
    public BotRouter onStart(BotHandler handler) {
        start = handler;
        return this;
    }

    /** Handles every event of the given type, whatever the last action was. */
    public BotRouter onEvent(Class<? extends BotEvent> eventType, BotHandler handler) {
        byEvent.add(new EventRoute(eventType, handler));
        return this;
    }

    /** Handles what follows the action with this name, e.g. the answer to a question. */
    public BotRouter on(String actionName, BotHandler handler) {
        byAction.put(actionName, handler);
        return this;
    }

    /** Handles anything no other route matched. */
    public BotRouter otherwise(BotHandler handler) {
        fallback = handler;
        return this;
    }

    /** Sends the turn to the first route that matches; does nothing when none does. */
    @Override
    public void handle(Conversation conversation) throws Exception {
        BotHandler handler = find(conversation);
        if (handler != null) {
            handler.handle(conversation);
        }
    }

    private BotHandler find(Conversation conversation) {
        for (EventRoute route : byEvent) {
            if (route.eventType().isInstance(conversation.event())) {
                return route.handler();
            }
        }

        String lastAction = conversation.lastAction();
        if (lastAction == null && start != null) {
            return start;
        }

        if (lastAction != null && byAction.containsKey(lastAction)) {
            return byAction.get(lastAction);
        }

        return fallback;
    }

    private record EventRoute(Class<? extends BotEvent> eventType, BotHandler handler) {
    }
}
