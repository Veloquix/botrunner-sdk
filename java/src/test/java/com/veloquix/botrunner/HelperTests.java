package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import com.veloquix.botrunner.actions.AllowedInput;
import com.veloquix.botrunner.actions.BotAction;
import com.veloquix.botrunner.actions.ConversationStrategy;
import com.veloquix.botrunner.actions.Documentation;
import com.veloquix.botrunner.actions.OutcomeData;
import com.veloquix.botrunner.actions.Prompt;
import com.veloquix.botrunner.actions.Tool;
import com.veloquix.botrunner.actions.Trigger;
import com.veloquix.botrunner.events.ConnectCallOutcome;
import com.veloquix.botrunner.events.MissedReason;
import com.veloquix.botrunner.internal.Json;
import com.veloquix.botrunner.internal.SecretCipher;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

class HelperTests {
    @Test
    void secretsOpenWithTheConversationKey() {
        JsonNode fixture = Fixtures.parse(Fixtures.read("secrets.json"));
        String key = fixture.get("key").textValue();

        for (JsonNode secret : fixture.get("secrets")) {
            assertEquals(secret.get("value").textValue(),
                    SecretCipher.open(key, secret.get("name").textValue(), secret.get("sealed").textValue()));
        }

        JsonNode wrong = fixture.get("wrongName");
        assertThrows(BotRunnerException.class,
                () -> SecretCipher.open(key, wrong.get("name").textValue(), wrong.get("sealed").textValue()));
        assertThrows(BotRunnerException.class, () -> SecretCipher.open(key, "crm-key", "not base64!"));
        assertThrows(BotRunnerException.class, () -> SecretCipher.open(null, "crm-key", "AAAA"));
    }

    @Test
    void secretsAndFilesAreFetchedWithTheApplicationToken() throws IOException {
        JsonNode fixture = Fixtures.parse(Fixtures.read("secrets.json"));
        JsonNode secret = fixture.get("secrets").get(0);
        Map<String, String> seen = new ConcurrentHashMap<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                String path = exchange.getRequestURI().getRawPath();
                seen.put(exchange.getRequestMethod() + " " + path,
                        exchange.getRequestHeaders().getFirst("Authorization") + " "
                                + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));

                byte[] reply;
                if (path.endsWith("/secrets")) {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    reply = ("{\"secrets\":{\"" + secret.get("name").textValue() + "\":\"" + secret.get("sealed").textValue() + "\"}}")
                            .getBytes(StandardCharsets.UTF_8);
                } else if (path.endsWith("/missing.txt")) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                } else {
                    exchange.getResponseHeaders().set("Content-Type", "text/markdown");
                    reply = "# Returns".getBytes(StandardCharsets.UTF_8);
                }

                exchange.sendResponseHeaders(200, reply.length);
                exchange.getResponseBody().write(reply);
            }
        });
        server.start();

        try {
            String id = "00000000-0000-0000-0000-000000000001";
            Conversation conversation = Conversation.fromJson("{\"conversationId\":\"" + id + "\",\"botRunnerUrl\":\"http://127.0.0.1:"
                    + server.getAddress().getPort() + "/base/\",\"secretKey\":\"" + fixture.get("key").textValue() + "\"}");

            assertEquals(secret.get("value").textValue(), conversation.getSecret("app-token", secret.get("name").textValue()));
            assertEquals("Bearer app-token {\"names\":[\"crm-key\"]}", seen.get("POST /base/v1/conversations/" + id + "/secrets"));

            BotFile file = conversation.getFile("app-token", "/docs/my returns+notes.md");
            assertEquals("# Returns", file.asText());
            assertEquals("text/markdown", file.contentType());
            assertEquals("/docs/my returns+notes.md", file.path());
            assertEquals("Bearer app-token ", seen.get("GET /base/v1/conversations/" + id + "/files/docs/my%20returns%2Bnotes.md"));

            BotRunnerException refused = assertThrows(BotRunnerException.class, () -> conversation.getFile("app-token", "missing.txt"));
            assertTrue(refused.getMessage().contains("404"));
        } finally {
            server.stop(0);
        }

        assertThrows(BotRunnerException.class,
                () -> Conversation.fromJson("{\"conversationId\":\"00000000-0000-0000-0000-000000000001\"}").getFile("t", "a.txt"));
    }

    @Test
    void datesMatchTheSharedVectors() {
        for (JsonNode vector : Fixtures.parse(Fixtures.read("dates.json"))) {
            String text = vector.get("text").textValue();
            LocalDate earliest = vector.has("earliest") ? LocalDate.parse(vector.get("earliest").textValue()) : null;
            DateParseOutput output = DateParsing.fromDigits(text, earliest, LocalDate.parse(vector.get("latest").textValue()));

            assertEquals(vector.get("result").textValue().toUpperCase(), output.result().name(), "'" + text + "' result");
            if (vector.has("date")) {
                assertEquals(vector.get("date").textValue(), output.date().toString(), "'" + text + "' date");
            }

            if (vector.has("alternate")) {
                assertEquals(vector.get("alternate").textValue(), output.alternate().toString(), "'" + text + "' alternate");
            }
        }

        assertEquals(DateParseResult.UNPARSEABLE, DateParsing.fromDigits(null).result());
        assertEquals(DateParseResult.UNPARSEABLE, DateParsing.fromDigits("99").result());
    }

    @Test
    void languagesMatchTheSharedCatalog() throws IllegalAccessException {
        List<String> expected = new ArrayList<>();
        for (JsonNode language : Fixtures.parse(Fixtures.read("../languages.json"))) {
            for (JsonNode variant : language.get("variants")) {
                expected.add(variant.get("code").textValue());
            }
        }

        List<String> actual = new ArrayList<>();
        for (Class<?> group : Languages.class.getDeclaredClasses()) {
            for (Field field : group.getDeclaredFields()) {
                actual.add((String) field.get(null));
            }
        }

        assertEquals(expected.stream().sorted().toList(), actual.stream().sorted().toList());
        assertEquals("en-US", Languages.English.UNITED_STATES);
    }

    @Test
    void everyActionAndPartIsRegisteredForSerialization() {
        List<Class<?>> bases = List.of(BotAction.class, AllowedInput.class, Tool.class, OutcomeData.class, Trigger.class,
                ConversationStrategy.class, Prompt.class, Documentation.class);

        for (Class<?> base : bases) {
            List<Class<?>> concrete = new ArrayList<>();
            collectConcrete(base, concrete);
            assertFalse(concrete.isEmpty());

            Set<String> names = new HashSet<>();
            for (Class<?> type : concrete) {
                JsonTypeName name = type.getAnnotation(JsonTypeName.class);
                assertNotNull(name, type.getSimpleName() + " has no wire type name");
                assertTrue(names.add(name.value()), type.getSimpleName() + " repeats the wire type name " + name.value());
            }
        }
    }

    private static void collectConcrete(Class<?> type, List<Class<?>> into) {
        if (!Modifier.isAbstract(type.getModifiers())) {
            into.add(type);
        }

        Class<?>[] permitted = type.getPermittedSubclasses();
        for (Class<?> subclass : permitted == null ? new Class<?>[0] : permitted) {
            collectConcrete(subclass, into);
        }
    }

    @Test
    void enumsUseBotRunnerNames() throws JsonProcessingException {
        assertEquals("\"SMS\"", Json.WIRE.writeValueAsString(ChannelType.SMS));
        assertEquals("\"DTMFAllowed\"", Json.WIRE.writeValueAsString(InputMode.KEYPAD));
        assertEquals("\"KeepAliveForUser\"", Json.WIRE.writeValueAsString(CloseStrategy.KEEP_ALIVE_FOR_USER));
        assertEquals(ChannelType.SMS, Json.WIRE.readValue("\"sms\"", ChannelType.class));
        assertEquals(ChannelType.SMS, Json.WIRE.readValue("2", ChannelType.class));
        assertEquals(ChannelType.UNKNOWN, Json.WIRE.readValue("\"Carrier pigeon\"", ChannelType.class));
        assertEquals(ChannelType.UNKNOWN, Json.WIRE.readValue("99", ChannelType.class));
        assertEquals(Speaker.LLM, Json.WIRE.readValue("\"llm\"", Speaker.class));
        assertEquals(MissedReason.MISSING_SKILL, Json.WIRE.readValue("\"MissingSkill\"", MissedReason.class));
        assertEquals("\"CallerHungUp\"", Json.WIRE.writeValueAsString(ConnectCallOutcome.CALLER_HUNG_UP));
        assertEquals(ConnectCallOutcome.CALLER_HUNG_UP, Json.WIRE.readValue("\"CallerHungUp\"", ConnectCallOutcome.class));
        assertEquals(ConnectCallOutcome.UNKNOWN, Json.WIRE.readValue("\"SolarFlare\"", ConnectCallOutcome.class));
    }
}
