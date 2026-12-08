package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebhookTests {
    private static final String ISSUER = "https://auth.veloquix.com/";
    private static final String KEY_ID = "test-key";
    private static final ObjectMapper PLAIN = new ObjectMapper();
    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();
    private static final KeyPair SIGNING_KEY = newKey();
    private static final KeyPair OTHER_KEY = newKey();

    private final BotHandler bot = conversation -> conversation.say("greeting", "Hello!");

    private int keyFetches;

    private static KeyPair newKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private BotRunner bot() {
        return bot(builder -> { });
    }

    private BotRunner bot(Consumer<BotRunner.Builder> configure) {
        return bot(configure, jwks(SIGNING_KEY, KEY_ID));
    }

    private BotRunner bot(Consumer<BotRunner.Builder> configure, String keys) {
        BotRunner.Builder builder = BotRunner.builder().accountId("1001").applicationId("App-1");
        configure.accept(builder);

        return builder.keyFetcher(url -> {
            keyFetches++;
            assertEquals("https://auth.veloquix.com/.well-known/jwks", url.toString());
            return keys;
        }).build();
    }

    private static String jwks(KeyPair key, String keyId) {
        RSAPublicKey publicKey = (RSAPublicKey) key.getPublic();
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("kty", "RSA");
        entry.put("use", "sig");
        entry.put("alg", "RS256");
        if (keyId != null) {
            entry.put("kid", keyId);
        }

        entry.put("n", URL.encodeToString(unsigned(publicKey.getModulus())));
        entry.put("e", URL.encodeToString(unsigned(publicKey.getPublicExponent())));
        return json(Map.of("keys", List.of(entry)));
    }

    private static byte[] unsigned(BigInteger number) {
        byte[] bytes = number.toByteArray();
        return bytes[0] == 0 ? java.util.Arrays.copyOfRange(bytes, 1, bytes.length) : bytes;
    }

    private static String json(Object value) {
        try {
            return PLAIN.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** A token as BotRunner sends it; the test changes one thing at a time before signing. */
    private static final class Token {
        final Map<String, Object> header = new LinkedHashMap<>();
        final Map<String, Object> claims = new LinkedHashMap<>();
        KeyPair key = SIGNING_KEY;

        Token() {
            long expires = Instant.now().plusSeconds(300).getEpochSecond();
            header.put("alg", "RS256");
            header.put("typ", "JWT");
            header.put("kid", KEY_ID);
            claims.put("iss", ISSUER);
            claims.put("AccountId", "1001");
            claims.put("ApplicationId", "app-1");
            claims.put("nbf", expires - 600);
            claims.put("exp", expires);
        }

        Token header(String name, Object value) {
            if (value == null) {
                header.remove(name);
            } else {
                header.put(name, value);
            }

            return this;
        }

        Token claim(String name, Object value) {
            if (value == null) {
                claims.remove(name);
            } else {
                claims.put(name, value);
            }

            return this;
        }

        Token expires(Instant when) {
            return claim("exp", when.getEpochSecond()).claim("nbf", when.getEpochSecond() - 600);
        }

        Token signedBy(KeyPair signer) {
            key = signer;
            return this;
        }

        String signingInput() {
            return URL.encodeToString(json(header).getBytes(StandardCharsets.UTF_8)) + "."
                    + URL.encodeToString(json(claims).getBytes(StandardCharsets.UTF_8));
        }

        String bearer() {
            try {
                Signature signer = Signature.getInstance("SHA256withRSA");
                signer.initSign(key.getPrivate());
                signer.update(signingInput().getBytes(StandardCharsets.US_ASCII));
                return "Bearer " + signingInput() + "." + URL.encodeToString(signer.sign());
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    private static String token() {
        return new Token().bearer();
    }

    private static InputStream body() {
        return new ByteArrayInputStream(Fixtures.read("requests/call-received.json").getBytes(StandardCharsets.UTF_8));
    }

    private int status(BotRunner runner, String authorization) throws Exception {
        return runner.process(authorization, body(), bot).statusCode();
    }

    @Test
    void validCallRunsTheBotAndReplies() throws Exception {
        WebhookResult result = bot().process(token(), body(), bot);

        assertEquals(200, result.statusCode());
        JsonNode response = Fixtures.parse(result.body());
        assertEquals("Talk", response.get("actions").get(0).get("type").textValue());
        assertEquals("Hello!", response.get("actions").get(0).get("message").textValue());
        assertEquals("00000000-0000-0000-0000-000000000001", response.get("conversationId").textValue());
    }

    @Test
    void bodyMayBeGivenAsBytesOrText() throws Exception {
        String json = Fixtures.read("requests/call-received.json");

        assertEquals(200, bot().process(token(), json, bot).statusCode());
        assertEquals(200, bot().process(token(), json.getBytes(StandardCharsets.UTF_8), bot).statusCode());
    }

    @Test
    void handlerSeesWhoTheCallIsFor() throws Exception {
        Conversation[] seen = new Conversation[1];

        bot().process(token(), body(), conversation -> seen[0] = conversation);

        assertEquals("1001", seen[0].accountId());
        assertEquals("app-1", seen[0].applicationId());
    }

    @Test
    void handlerExceptionsPropagate() {
        assertThrows(IllegalStateException.class, () -> bot().process(token(), body(), conversation -> {
            throw new IllegalStateException("boom");
        }));
    }

    @Test
    void keysAreFetchedOnceAndReused() throws Exception {
        BotRunner runner = bot();

        runner.process(token(), body(), bot);
        runner.process(token(), body(), bot);

        assertEquals(1, keyFetches);
    }

    @Test
    void unknownSigningKeyIsRefusedWithoutRefetchingStraightAway() throws Exception {
        BotRunner runner = bot();

        assertEquals(401, status(runner, new Token().header("kid", "rotated").bearer()));
        assertEquals(401, status(runner, new Token().header("kid", "rotated").bearer()));
        assertEquals(1, keyFetches);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "Basic abc", "Bearer not-a-token", "Bearer a.b.c", "Bearer a.b.c.d", "Bearer"})
    void missingOrMalformedTokenIsRefused(String header) throws Exception {
        WebhookResult result = bot().process(header, body(), bot);

        assertEquals(401, result.statusCode());
        assertNull(result.body());
    }

    @Test
    void wrongAccountOrApplicationIsRefused() throws Exception {
        assertEquals(401, status(bot(), new Token().claim("AccountId", "2002").bearer()));
        assertEquals(401, status(bot(), new Token().claim("ApplicationId", "app-2").bearer()));
        assertEquals(401, status(bot(), new Token().claim("AccountId", null).bearer()));
        assertEquals(401, status(bot(), new Token().claim("ApplicationId", " ").bearer()));
    }

    @Test
    void idsMayBeNumbersAndAreComparedWithoutRegardToCase() throws Exception {
        assertEquals(200, status(bot(), new Token().claim("AccountId", 1001).claim("ApplicationId", "APP-1").bearer()));
    }

    @Test
    void wrongIssuerExpiredOrForgedIsRefused() throws Exception {
        assertEquals(401, status(bot(), new Token().claim("iss", "https://auth.example.test/").bearer()));
        assertEquals(401, status(bot(), new Token().claim("iss", null).bearer()));
        assertEquals(401, status(bot(), new Token().expires(Instant.now().minusSeconds(3600)).bearer()));
        assertEquals(401, status(bot(), new Token().signedBy(OTHER_KEY).bearer()));
    }

    @Test
    void lifetimeIsCheckedWithFiveMinutesOfSkew() throws Exception {
        long now = Instant.now().getEpochSecond();

        assertEquals(200, status(bot(), new Token().claim("exp", now - 240).claim("nbf", now - 900).bearer()));
        assertEquals(401, status(bot(), new Token().claim("exp", now - 360).claim("nbf", now - 900).bearer()));
        assertEquals(200, status(bot(), new Token().claim("nbf", now + 240).claim("exp", now + 900).bearer()));
        assertEquals(401, status(bot(), new Token().claim("nbf", now + 360).claim("exp", now + 900).bearer()));
        assertEquals(200, status(bot(), new Token().claim("nbf", null).bearer()));
        assertEquals(401, status(bot(), new Token().claim("exp", null).bearer()));
        assertEquals(401, status(bot(), new Token().claim("exp", "tomorrow").bearer()));
    }

    @Test
    void onlyRs256SignaturesAreAccepted() throws Exception {
        Token unsigned = new Token().header("alg", "none");
        assertEquals(401, status(bot(), "Bearer " + unsigned.signingInput() + "."));
        assertEquals(401, status(bot(), "Bearer " + unsigned.signingInput() + ".AAAA"));

        // A shared-secret signature made with the public key, which anyone can download.
        Token symmetric = new Token().header("alg", "HS256");
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SIGNING_KEY.getPublic().getEncoded(), "HmacSHA256"));
        String forged = URL.encodeToString(mac.doFinal(symmetric.signingInput().getBytes(StandardCharsets.US_ASCII)));
        assertEquals(401, status(bot(), "Bearer " + symmetric.signingInput() + "." + forged));

        assertEquals(401, status(bot(), new Token().header("alg", "RS512").bearer()));
        assertEquals(401, status(bot(), new Token().header("alg", "rs256").bearer()));
        assertEquals(401, status(bot(), new Token().header("alg", null).bearer()));
    }

    @Test
    void tamperedClaimsAreRefused() throws Exception {
        String[] parts = new Token().bearer().split("\\.");
        String swapped = new Token().claim("AccountId", "2002").signingInput().split("\\.")[1];
        BotRunner runner = bot(builder -> builder.authorize((accountId, applicationId) -> true));

        assertEquals(200, status(runner, String.join(".", parts)));
        assertEquals(401, status(runner, parts[0] + "." + swapped + "." + parts[2]));
    }

    @Test
    void tokenWithoutKeyIdUsesTheOnlyPublishedKey() throws Exception {
        assertEquals(200, status(bot(), new Token().header("kid", null).bearer()));
        assertEquals(401, status(bot(), new Token().header("kid", null).signedBy(OTHER_KEY).bearer()));

        String twoKeys = "{\"keys\":[" + jwks(SIGNING_KEY, "a").substring(9).replaceFirst("]}$", "") + ","
                + jwks(OTHER_KEY, "b").substring(9).replaceFirst("]}$", "") + "]}";
        assertEquals(401, status(bot(builder -> { }, twoKeys), new Token().header("kid", null).bearer()));
        assertEquals(200, status(bot(builder -> { }, twoKeys), new Token().header("kid", "a").bearer()));
        assertEquals(401, status(bot(builder -> { }, twoKeys), new Token().header("kid", "b").bearer()));
    }

    @Test
    void bothNamesOfTheDefaultIssuerAreAccepted() throws Exception {
        assertEquals(200, status(bot(), new Token().claim("iss", "https://auth.live.veloquix.com").bearer()));
        assertEquals(200, status(bot(), new Token().claim("iss", "https://auth.veloquix.com").bearer()));
    }

    @Test
    void anotherAuthorityOnlyTrustsItself() throws Exception {
        BotRunner runner = BotRunner.builder().accountId("1001").applicationId("app-1")
                .authority("https://login.example.test")
                .keyFetcher(url -> {
                    assertEquals("https://login.example.test/.well-known/jwks", url.toString());
                    return jwks(SIGNING_KEY, KEY_ID);
                })
                .build();

        assertEquals(200, status(runner, new Token().claim("iss", "https://login.example.test").bearer()));
        assertEquals(200, status(runner, new Token().claim("iss", "https://login.example.test/").bearer()));
        assertEquals(401, status(runner, token()));
    }

    @Test
    void authorizeReplacesTheFixedIds() throws Exception {
        BotRunner runner = BotRunner.builder()
                .authorize((accountId, applicationId) -> accountId.equals("2002") && applicationId.equals("app-9"))
                .keyFetcher(url -> jwks(SIGNING_KEY, KEY_ID))
                .build();

        assertEquals(200, status(runner, new Token().claim("AccountId", "2002").claim("ApplicationId", "app-9").bearer()));
        assertEquals(401, status(runner, token()));
    }

    @Test
    void unreachableKeysRefuseTheCall() throws Exception {
        BotRunner runner = BotRunner.builder().accountId("1001").applicationId("app-1")
                .keyFetcher(url -> {
                    throw new java.io.IOException("offline");
                })
                .build();

        assertEquals(401, status(runner, token()));
    }

    @Test
    void unreadableBodyIsABadRequest() throws Exception {
        WebhookResult result = bot().process(token(), "{ nope", bot);

        assertEquals(400, result.statusCode());
        assertNull(result.body());
        assertEquals(400, bot().process(token(), "null", bot).statusCode());
        assertEquals(400, bot().process(token(), "", bot).statusCode());
    }

    @Test
    void missingConfigurationFailsAtStartup() {
        assertThrows(BotRunnerException.class, () -> BotRunner.builder().build());
        assertThrows(BotRunnerException.class, () -> BotRunner.builder().accountId("1").build());
        assertThrows(BotRunnerException.class,
                () -> BotRunner.builder().accountId("1").applicationId("2").authority("http://plain.example.test").build());
        assertThrows(BotRunnerException.class,
                () -> BotRunner.builder().accountId("1").applicationId("2").authority("not a url").build());
    }

    @Test
    void builtInHttpHandlerAnswersOverHttp() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/botrunner", bot().httpHandler(bot));
        server.createContext("/broken", bot().httpHandler(conversation -> {
            throw new IllegalStateException("boom");
        }));
        server.start();

        try (HttpClient client = HttpClient.newHttpClient()) {
            String root = "http://127.0.0.1:" + server.getAddress().getPort();
            HttpRequest.BodyPublisher json = HttpRequest.BodyPublishers.ofString(Fixtures.read("requests/call-received.json"));

            HttpResponse<String> accepted = client.send(
                    HttpRequest.newBuilder(URI.create(root + "/botrunner")).header("Authorization", token()).POST(json).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, accepted.statusCode());
            assertEquals("application/json", accepted.headers().firstValue("Content-Type").orElseThrow());
            assertEquals("Hello!", Fixtures.parse(accepted.body()).get("actions").get(0).get("message").textValue());

            HttpResponse<String> refused = client.send(
                    HttpRequest.newBuilder(URI.create(root + "/botrunner")).POST(json).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(401, refused.statusCode());
            assertEquals("", refused.body());

            HttpResponse<String> wrongMethod = client.send(
                    HttpRequest.newBuilder(URI.create(root + "/botrunner")).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(405, wrongMethod.statusCode());

            HttpResponse<String> failed = client.send(
                    HttpRequest.newBuilder(URI.create(root + "/broken")).header("Authorization", token()).POST(json).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(500, failed.statusCode());
        } finally {
            server.stop(0);
        }
    }
}
