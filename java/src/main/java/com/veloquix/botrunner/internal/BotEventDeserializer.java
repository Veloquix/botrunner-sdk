package com.veloquix.botrunner.internal;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.ObjectCodec;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.ChannelType;
import com.veloquix.botrunner.events.*;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Reads the event BotRunner sent into its concrete type. A type this SDK does not know becomes an
 * {@link UnknownEvent} so that a newer BotRunner never breaks an older bot.
 */
final class BotEventDeserializer extends JsonDeserializer<BotEvent> {
    private static final Map<String, Class<? extends BotEvent>> TYPES = new HashMap<>();

    static {
        register("NumericAnswerReceived", NumericAnswerReceived.class);
        register("StringAnswerReceived", StringAnswerReceived.class);
        register("YesNoAnswerReceived", YesNoAnswerReceived.class);
        register("DTMFAnswerReceived", DTMFAnswerReceived.class);
        register("NLPAnswerReceived", NLPAnswerReceived.class);
        register("UserNeedsTime", UserNeedsTime.class);
        register("UserIsReady", UserIsReady.class);
        register("UserWantsHelp", UserWantsHelp.class);
        register("UserDoesntKnow", UserDoesntKnow.class);
        register("InvalidAnswerReceived", InvalidAnswerReceived.class);
        register("CallReceived", CallReceived.class);
        register("OutboundCallStarted", OutboundCallStarted.class);
        register("SMSReceived", SMSReceived.class);
        register("MessageReceived", MessageReceived.class);
        register("Ready", Ready.class);
        register("Stalled", Stalled.class);
        register("NoAudioDetected", NoAudioDetected.class);
        register("SystemFailure", SystemFailure.class);
        register("ChannelClosed", ChannelClosed.class);
        register("ConversationEnded", ConversationEnded.class);
        register("ConversationAbandoned", ConversationAbandoned.class);
        register("ConversationResumed", ConversationResumed.class);
        register("UserDisconnected", UserDisconnected.class);
        register("UserReconnected", UserReconnected.class);
        register("MessageRecorded", MessageRecorded.class);
        register("ConnectionMissed", ConnectionMissed.class);
        register("ConnectionMade", ConnectionMade.class);
        register("ConnectionClosed", ConnectionClosed.class);
        register("ConnectionsJoined", ConnectionsJoined.class);
        register("ConnectCallFinished", ConnectCallFinished.class);
        register("TransferStarted", TransferStarted.class);
        register("ListenerTriggered", ListenerTriggered.class);
        register("ListenerStopped", ListenerStopped.class);
        register("UtteranceTranslated", UtteranceTranslated.class);
        register("TranslationStopped", TranslationStopped.class);
        register("QueueEntered", QueueEntered.class);
        register("QueueUpdate", QueueUpdate.class);
        register("QueueCallbackScheduled", QueueCallbackScheduled.class);
        register("QueueCallbackRefused", QueueCallbackRefused.class);
        register("QueueCallbackAnswered", QueueCallbackAnswered.class);
        register("QueueConnected", QueueConnected.class);
        register("QueueLeft", QueueLeft.class);
        register("LLMComplete", LLMComplete.class);
        register("LLMToolCalls", LLMToolCalls.class);
        register("NLPAnalysisComplete", NLPAnalysisComplete.class);
    }

    private static void register(String name, Class<? extends BotEvent> type) {
        TYPES.put(name.toLowerCase(Locale.ROOT), type);
    }

    @Override
    public BotEvent deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        ObjectCodec codec = parser.getCodec();
        JsonNode root = codec.readTree(parser);
        if (root == null || !root.isObject()) {
            return null;
        }

        // The type is not guaranteed to be the first property, so the whole object is read before choosing.
        String name = text(root, "type");
        Class<? extends BotEvent> type = name == null ? null : TYPES.get(name.toLowerCase(Locale.ROOT));
        if (type != null) {
            return codec.treeToValue(root, type);
        }

        JsonNode connectionId = property(root, "connectionId");
        JsonNode channel = property(root, "channel");
        return new UnknownEvent(
                name,
                connectionId == null || connectionId.isNull() ? null : codec.treeToValue(connectionId, UUID.class),
                channel == null || channel.isNull() ? null : codec.treeToValue(channel, ChannelType.class),
                root);
    }

    private static String text(JsonNode root, String name) {
        JsonNode value = property(root, name);
        return value != null && value.isTextual() ? value.textValue() : null;
    }

    private static JsonNode property(JsonNode root, String name) {
        for (Map.Entry<String, JsonNode> property : root.properties()) {
            if (property.getKey().equalsIgnoreCase(name)) {
                return property.getValue();
            }
        }

        return null;
    }
}
