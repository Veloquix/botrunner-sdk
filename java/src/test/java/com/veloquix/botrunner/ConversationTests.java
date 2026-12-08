package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.actions.AskQuestion;
import com.veloquix.botrunner.actions.LlmChat;
import com.veloquix.botrunner.events.ConversationEnded;
import org.junit.jupiter.api.Test;

class ConversationTests {
    private static Conversation chat() {
        return Conversation.fromJson(Fixtures.read("requests/chat-answer.json"));
    }

    private static Conversation call() {
        return Conversation.fromJson(Fixtures.read("requests/call-received.json"));
    }

    private record Order(int id, String[] items) {
    }

    private enum Tier { GOLD, SILVER }

    @Test
    void nothingChangedSendsNoUpdates() {
        JsonNode response = Fixtures.parse(chat().toResponseJson());

        assertTrue(response.get("actions").isEmpty());
        assertTrue(response.get("dataUpdates").isEmpty());
    }

    @Test
    void variablesReadAndConvert() {
        Variables variables = chat().variables();

        assertEquals("gold", variables.get("customer.tier"));
        assertNull(variables.get("missing"));
        assertEquals("fallback", variables.get("missing", "fallback"));
        assertEquals(2, variables.getInt("FailureCount").orElseThrow());
        assertEquals(2L, variables.getLong("FailureCount").orElseThrow());
        assertEquals(2.0, variables.getDouble("FailureCount").orElseThrow());
        assertTrue(variables.getBoolean("user.verified").orElseThrow());
        assertTrue(variables.getInt("missing").isEmpty());
        assertTrue(variables.getInt("customer.tier").isEmpty());
        assertTrue(variables.getBoolean("customer.tier").isEmpty());
        assertTrue(variables.contains("pin"));
        assertTrue(variables.names().contains("order"));
        assertEquals(Tier.GOLD, variables.getJson("customer.tier", Tier.class).orElseThrow());
        assertEquals(2, variables.getJson("FailureCount", Integer.class).orElseThrow());
        assertTrue(variables.getJson("customer.tier", Order.class).isEmpty());

        Order order = variables.getJson("order", Order.class).orElseThrow();
        assertEquals(42, order.id());
        assertArrayEquals(new String[] {"tea", "cups"}, order.items());
    }

    @Test
    void variablesWriteAndRoundTrip() {
        Variables variables = chat().variables();

        variables.set("order", new Order(7, new String[] {"mug"}));
        variables.set("ratio", 1.5);
        variables.set("whole", 3.0);
        variables.set("flag", true);
        variables.set("tier", Tier.SILVER);
        variables.set("pin", "9999");
        variables.set("customer.tier", null);

        assertEquals(7, variables.getJson("order", Order.class).orElseThrow().id());
        assertEquals("{\"id\":7,\"items\":[\"mug\"]}", variables.get("order"));
        assertEquals("1.5", variables.get("ratio"));
        assertEquals("3", variables.get("whole"));
        assertEquals("true", variables.get("flag"));
        assertEquals("SILVER", variables.get("tier"));
        assertTrue(variables.isSensitive("pin"));
        assertFalse(variables.contains("customer.tier"));
    }

    @Test
    void variableOptionsReplaceHowAValueIsTreated() {
        Variables variables = chat().variables();

        variables.set("pin", "0000", VariableOption.SHARE_WITH_AGENT);
        variables.set("card", "4111", VariableOption.SENSITIVE);

        assertFalse(variables.isSensitive("pin"));
        assertTrue(variables.isSharedWithAgent("pin"));
        assertTrue(variables.isSensitive("card"));
        assertFalse(variables.isSharedWithAgent("card"));
    }

    @Test
    void settingTheSameValueIsNotAChange() {
        Conversation conversation = chat();
        conversation.variables().set("customer.tier", "gold");
        conversation.tags().add("vip");

        assertTrue(Fixtures.parse(conversation.toResponseJson()).get("dataUpdates").isEmpty());
    }

    @Test
    void languageDefaultsAndValidates() {
        Conversation conversation = call();

        assertEquals("en-US", conversation.language());
        assertFalse(conversation.variables().contains("CurrentLanguage"));
        conversation.setLanguage(Languages.Spanish.MEXICO);
        assertEquals("es-MX", conversation.variables().get("CurrentLanguage"));
        assertThrows(BotRunnerException.class, () -> conversation.setLanguage(" "));
    }

    @Test
    void settingsClearWhenUnset() {
        Conversation conversation = chat();
        conversation.setParkingMinutes(20);
        conversation.setParkingMinutes(null);
        conversation.setTimeZone("  ");

        assertNull(conversation.parkingMinutes());
        assertNull(conversation.timeZone());
        assertFalse(conversation.variables().contains("ParkingMinutes"));
    }

    @Test
    void expectContactsAppendsWithoutDuplicates() {
        Conversation conversation = chat();
        conversation.expectContacts("+15551230001", " Dana@Example.test ", "dana@example.test", "");

        assertEquals("+15551230001,Dana@Example.test", conversation.variables().get("ExpectedContacts"));
    }

    @Test
    void textReadsTheCatalogInTheConversationLanguage() {
        MessageCatalog messages = new MessageCatalog()
                .add("greeting", "en-US", "Hello")
                .add("greeting", "es-MX", "Hola");
        Conversation conversation = Conversation.fromJson(Fixtures.read("requests/chat-answer.json"), messages);

        assertEquals("Hola", conversation.text("greeting"));
        assertThrows(BotRunnerException.class, () -> conversation.text("farewell"));
    }

    @Test
    void askOnAChannelThatIsNotOpenThrows() {
        assertThrows(BotRunnerException.class, () -> call().add(new AskQuestion("q", "Hi?").channel(ChannelType.CHAT)));
        assertThrows(BotRunnerException.class, () -> chat().add(new AskQuestion("q", "Hi?").channel(ChannelType.PHONE)));
        chat().add(new AskQuestion("q", "Hi?").channel(ChannelType.SMS));

        // A channel chained onto the shortcut is set after the question was queued, so it is checked with the response.
        Conversation chained = call();
        chained.ask("q", "Hi?").channel(ChannelType.CHAT);
        assertThrows(BotRunnerException.class, chained::toResponseJson);

        Conversation texted = chat();
        texted.ask("q", "Hi?").channel(ChannelType.SMS);
        texted.toResponseJson();
    }

    @Test
    void incompleteActionsAreRejected() {
        Conversation conversation = call();
        conversation.add(new LlmChat("chat", null));

        BotRunnerException error = assertThrows(BotRunnerException.class, conversation::toResponseJson);
        assertTrue(error.getMessage().contains("chat"));
    }

    @Test
    void actionsCanBeInspected() {
        Conversation conversation = call();
        conversation.say("greeting", "Hello");
        conversation.ask("ask-name", "Who is this?").acceptText();

        assertEquals(2, conversation.actions().size());
        assertEquals("ask-name", conversation.actions().get(1).name());
        assertEquals("Who is this?", ((AskQuestion) conversation.actions().get(1)).message());
    }

    @Test
    void placeholdersUseBotRunnerSyntax() {
        assertEquals("$V{name}", Placeholder.variable("name"));
        assertEquals("$S{crm-key}", Placeholder.secret("crm-key"));
    }

    @Test
    void malformedJsonIsReported() {
        assertThrows(BotRunnerException.class, () -> Conversation.fromJson("{ nope"));
        assertThrows(BotRunnerException.class, () -> Conversation.fromJson("null"));
    }

    @Test
    void routerPicksEventThenStartThenActionThenFallback() throws Exception {
        String[] hit = new String[1];

        BotRouter router = new BotRouter()
                .onEvent(ConversationEnded.class, conversation -> hit[0] = "ended")
                .onStart(conversation -> hit[0] = "start")
                .on("ask-name", conversation -> hit[0] = "name")
                .otherwise(conversation -> hit[0] = "fallback");

        router.handle(call());
        assertEquals("start", hit[0]);

        router.handle(chat());
        assertEquals("name", hit[0]);

        router.handle(Conversation.fromJson(Fixtures.read("requests/ready.json")));
        assertEquals("fallback", hit[0]);

        String ended = "{\"conversationId\":\"00000000-0000-0000-0000-000000000001\",\"lastAction\":\"ask-name\","
                + "\"state\":{\"type\":\"ConversationEnded\",\"byUser\":true}}";
        router.handle(Conversation.fromJson(ended));
        assertEquals("ended", hit[0]);
    }
}
