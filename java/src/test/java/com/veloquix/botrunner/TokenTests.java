package com.veloquix.botrunner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.veloquix.botrunner.internal.SigningCertificate;
import com.veloquix.botrunner.internal.TokenValidator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/** The shared cases in {@code spec/fixtures/tokens.json}: which tokens are accepted, and on what evidence. */
class TokenTests {
    private static final JsonNode FIXTURE = Fixtures.parse(Fixtures.read("tokens.json"));

    @TestFactory
    Stream<DynamicTest> sharedCases() {
        return StreamSupport.stream(FIXTURE.get("cases").spliterator(), false)
                .map(entry -> DynamicTest.dynamicTest(entry.get("name").asText(), () -> check(entry)));
    }

    @Test
    void shipsTheAuthorityInTheSpec() throws IOException {
        assertEquals(Files.readString(Path.of("..", "spec", "ca.crt")), SigningCertificate.AUTHORITY);
    }

    private static void check(JsonNode entry) {
        AtomicInteger fetches = new AtomicInteger();
        TokenValidator validator = new TokenValidator("https://auth.veloquix.com/", (account, application) -> true, url -> {
            fetches.incrementAndGet();
            return FIXTURE.get("keys").toString();
        }, FIXTURE.get("authority").asText());

        assertEquals(entry.get("accepted").asBoolean(), validator.validate("Bearer " + entry.get("token").asText()) != null);
        assertEquals(entry.get("mayFetchKeys").asBoolean(), fetches.get() > 0);
    }
}
