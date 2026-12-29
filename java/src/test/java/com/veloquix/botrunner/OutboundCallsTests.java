package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.internal.CallTransport;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Starting a call from your own code, against {@code spec/fixtures/outbound-calls.json}: what is sent,
 * what each answer becomes, and how the application's token is fetched and kept.
 */
class OutboundCallsTests {
    private static final String ENDPOINT = "https://calls.example";
    private static final String AUTHORITY = "https://auth.example";
    private static final JsonNode SPEC = Fixtures.parse(Fixtures.read("outbound-calls.json"));

    @TestFactory
    Stream<DynamicTest> eachCallIsSentAsTheFixtureSays() {
        return StreamSupport.stream(SPEC.get("calls").spliterator(), false)
                .map(spec -> DynamicTest.dynamicTest(spec.get("name").asText(), () -> {
                    Veloquix veloquix = new Veloquix();
                    callsFor(veloquix).start(callFrom(spec));

                    assertEquals(1, veloquix.calls.size());
                    Sent sent = veloquix.calls.get(0);
                    assertEquals(ENDPOINT + SPEC.get("path").asText(), sent.url());
                    assertEquals("Bearer token-1", sent.headers().get("Authorization"));
                    assertEquals("application/json", sent.headers().get("Content-Type"));
                    assertEquals(spec.get("body"), Fixtures.parse(sent.body()), "sent " + sent.body());
                }));
    }

    @TestFactory
    Stream<DynamicTest> eachAnswerBecomesWhatTheFixtureSays() {
        return StreamSupport.stream(SPEC.get("answers").spliterator(), false)
                .map(answer -> DynamicTest.dynamicTest(answer.get("name").asText(), () -> {
                    Veloquix veloquix = new Veloquix();
                    veloquix.status = answer.get("status").asInt();
                    veloquix.body = answer.get("body").asText();
                    OutboundCalls calls = callsFor(veloquix);
                    OutboundCall call = callFrom(SPEC.get("calls").get(0));

                    if (!answer.has("errorStatus")) {
                        StartedCall started = calls.start(call);
                        assertEquals(answer.get("conversationId").asText(), started.conversationId());
                        assertEquals(answer.get("connectionId").asText(), started.connectionId());
                        return;
                    }

                    OutboundCallException refused = assertThrows(OutboundCallException.class, () -> calls.start(call));
                    assertEquals(answer.get("errorStatus").asInt(), refused.status());
                    assertTrue(refused.getMessage().contains(answer.get("errorContains").asText()), refused.getMessage());
                }));
    }

    @Test
    void theTokenIsAskedForOnceAsTheFixtureSaysAndKept() {
        Veloquix veloquix = new Veloquix();
        OutboundCalls calls = callsFor(veloquix);
        calls.start(callFrom(SPEC.get("calls").get(0)));
        calls.start(callFrom(SPEC.get("calls").get(0)));

        assertEquals(1, veloquix.tokenRequests.size());
        Sent asked = veloquix.tokenRequests.get(0);
        assertEquals(AUTHORITY + SPEC.get("tokenPath").asText(), asked.url());
        assertEquals("application/x-www-form-urlencoded", asked.headers().get("Content-Type"));

        Map<String, String> form = new HashMap<>();
        for (String pair : asked.body().split("&")) {
            String[] parts = pair.split("=", 2);
            form.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
        }

        Map<String, String> expected = new HashMap<>();
        SPEC.get("tokenForm").properties().forEach(field -> expected.put(field.getKey(), field.getValue().asText()));
        assertEquals(expected, form);
        assertEquals(2, veloquix.calls.size());
    }

    @Test
    void aRefusedTokenIsReplacedOnceThenTheCallGoesThrough() {
        Veloquix veloquix = new Veloquix();
        veloquix.refuseFirstToken = true;
        StartedCall started = callsFor(veloquix).start(callFrom(SPEC.get("calls").get(0)));

        assertNotNull(started.conversationId());
        assertEquals(2, veloquix.tokenRequests.size());
        assertEquals(List.of("Bearer token-1", "Bearer token-2"),
                veloquix.calls.stream().map(call -> call.headers().get("Authorization")).toList());
    }

    @Test
    void aTokenThatIsNeverAcceptedIsAnErrorNotALoop() {
        Veloquix veloquix = new Veloquix();
        veloquix.status = 401;
        veloquix.body = "";
        OutboundCalls calls = callsFor(veloquix);
        OutboundCallException refused =
                assertThrows(OutboundCallException.class, () -> calls.start(callFrom(SPEC.get("calls").get(0))));

        assertEquals(401, refused.status());
        assertEquals(2, veloquix.calls.size());
    }

    @Test
    void noTokenIssuedSaysWhy() {
        Veloquix veloquix = new Veloquix();
        veloquix.tokenStatus = 400;
        veloquix.tokenBody = "{\"error\":\"invalid_client\",\"error_description\":\"Unknown client.\"}";
        OutboundCalls calls = callsFor(veloquix);
        OutboundCallException refused =
                assertThrows(OutboundCallException.class, () -> calls.start(callFrom(SPEC.get("calls").get(0))));

        assertTrue(refused.getMessage().contains("Unknown client."), refused.getMessage());
        assertEquals(400, refused.status());
        assertTrue(veloquix.calls.isEmpty());
    }

    @Test
    void aTokenProviderReplacesTheClientIdAndSecret() {
        Veloquix veloquix = new Veloquix();
        OutboundCalls calls = OutboundCalls.builder()
                .accountId(SPEC.get("accountId").asText())
                .applicationId(SPEC.get("applicationId").asText())
                .tokenProvider(() -> "my-own-token")
                .endpoint(ENDPOINT)
                .transport(veloquix)
                .build();
        calls.start(callFrom(SPEC.get("calls").get(0)));

        assertTrue(veloquix.tokenRequests.isEmpty());
        assertEquals("Bearer my-own-token", veloquix.calls.get(0).headers().get("Authorization"));
    }

    @Test
    void noAnswerAtAllIsAnErrorWithoutAStatus() {
        OutboundCalls calls = OutboundCalls.builder()
                .accountId(SPEC.get("accountId").asText())
                .applicationId(SPEC.get("applicationId").asText())
                .tokenProvider(() -> "my-own-token")
                .endpoint(ENDPOINT)
                .transport((url, headers, body) -> {
                    throw new IOException("connection refused");
                })
                .build();
        OutboundCallException unreachable =
                assertThrows(OutboundCallException.class, () -> calls.start(callFrom(SPEC.get("calls").get(0))));

        assertNull(unreachable.status());
        assertTrue(unreachable.getMessage().contains(ENDPOINT), unreachable.getMessage());
    }

    @Test
    void whatIsMissingIsSaidBeforeAnythingIsSent() {
        assertThrows(OutboundCallException.class, () -> OutboundCalls.builder().clientId("a").clientSecret("b").build());
        assertThrows(OutboundCallException.class, () -> OutboundCalls.builder().accountId("7").applicationId("x").build());
    }

    @Test
    void aCallWithoutBothNumbersIsNeverSent() {
        Veloquix veloquix = new Veloquix();
        OutboundCalls calls = callsFor(veloquix);
        assertThrows(OutboundCallException.class, () -> calls.start(new OutboundCall("+12145550100", null)));
        assertThrows(OutboundCallException.class, () -> calls.start(new OutboundCall(" ", "+12145550199")));

        assertTrue(veloquix.calls.isEmpty());
        assertTrue(veloquix.tokenRequests.isEmpty());
    }

    private static OutboundCalls callsFor(Veloquix veloquix) {
        return OutboundCalls.builder()
                .accountId(SPEC.get("accountId").asText())
                .applicationId(SPEC.get("applicationId").asText())
                .clientId(SPEC.get("clientId").asText())
                .clientSecret(SPEC.get("clientSecret").asText())
                .endpoint(ENDPOINT)
                .authority(AUTHORITY)
                .transport(veloquix)
                .build();
    }

    private static OutboundCall callFrom(JsonNode spec) {
        OutboundCall call = new OutboundCall(spec.get("to").asText(), spec.get("from").asText());
        if (spec.has("timeoutSeconds")) {
            call.timeout(java.time.Duration.ofSeconds(spec.get("timeoutSeconds").asInt()));
        }

        if (spec.has("detectAnsweringMachine")) {
            call.detectAnsweringMachine(spec.get("detectAnsweringMachine").asBoolean());
        }

        if (spec.has("actionName")) {
            call.actionName(spec.get("actionName").asText());
        }

        return call;
    }

    /** One request as the stand-in received it. */
    private record Sent(String url, Map<String, String> headers, String body) {
    }

    /** Stands in for Veloquix: issues numbered tokens and answers the call route with what the test set. */
    private static final class Veloquix implements CallTransport {
        private int status = 202;
        private String body = SPEC.get("answers").get(0).get("body").asText();
        private int tokenStatus = 200;
        private String tokenBody;
        private boolean refuseFirstToken;
        private final List<Sent> calls = new ArrayList<>();
        private final List<Sent> tokenRequests = new ArrayList<>();

        @Override
        public Response post(String url, Map<String, String> headers, String sent) {
            if (url.startsWith(AUTHORITY)) {
                tokenRequests.add(new Sent(url, headers, sent));
                return new Response(tokenStatus, tokenBody != null
                        ? tokenBody
                        : "{\"access_token\":\"token-" + tokenRequests.size() + "\",\"expires_in\":3600}");
            }

            calls.add(new Sent(url, headers, sent));
            if (refuseFirstToken && calls.size() == 1) {
                return new Response(401, "");
            }

            return new Response(status, body);
        }
    }
}
