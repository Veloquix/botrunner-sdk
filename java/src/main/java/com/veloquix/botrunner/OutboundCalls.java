package com.veloquix.botrunner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.veloquix.botrunner.internal.CallTransport;
import com.veloquix.botrunner.internal.Json;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Starts a phone call from your own code when no conversation is open: a reminder at nine, an alert when
 * a job fails. (Inside a conversation, return an {@code OutboundDial} action instead.) The bot calls
 * {@link OutboundCall#to()} from one of its own numbers, and everything that follows reaches your handler
 * like any other conversation. Outbound calling must be enabled for the application. Make one and keep
 * it: it is safe to share between threads, and holds the application's token between calls.
 *
 * <pre>{@code
 * OutboundCalls calls = OutboundCalls.builder()
 *         .accountId("7")
 *         .applicationId("…")
 *         .clientId("…")
 *         .clientSecret("…")
 *         .build();
 *
 * StartedCall call = calls.start(new OutboundCall("+12145550100", "+12145550199"));
 * }</pre>
 */
public final class OutboundCalls {
    /** Where calls are started unless the builder says otherwise. */
    public static final String DEFAULT_ENDPOINT = "https://omni-ingress.live.veloquix.com";

    /** Where application tokens come from unless the builder says otherwise. */
    public static final String DEFAULT_AUTHORITY = "https://auth.veloquix.com";

    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    private final String url;
    private final String authority;
    private final String clientId;
    private final String clientSecret;
    private final Supplier<String> tokenProvider;
    private final CallTransport transport;

    private final Object tokenLock = new Object();
    private String token;
    private Instant tokenExpires = Instant.MIN;

    private OutboundCalls(Builder builder) {
        if (isBlank(builder.accountId) || isBlank(builder.applicationId)) {
            throw new OutboundCallException("Set accountId and applicationId: the bot that places the call.");
        }

        if (builder.tokenProvider == null && (isBlank(builder.clientId) || isBlank(builder.clientSecret))) {
            throw new OutboundCallException(
                    "Set clientId and clientSecret, from the application's page in the portal (or tokenProvider).");
        }

        String endpoint = isBlank(builder.endpoint) ? DEFAULT_ENDPOINT : builder.endpoint;
        this.url = trimEnd(endpoint) + "/v1/accounts/" + escape(builder.accountId.strip())
                + "/applications/" + escape(builder.applicationId.strip()) + "/outbound/calls";
        this.authority = trimEnd(isBlank(builder.authority) ? DEFAULT_AUTHORITY : builder.authority);
        this.clientId = builder.clientId;
        this.clientSecret = builder.clientSecret;
        this.tokenProvider = builder.tokenProvider;
        this.transport = builder.transport != null ? builder.transport : jdkTransport();
    }

    /** Starts describing the application that places the calls, and how it signs in. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Starts the call and returns as soon as it is ringing out, not when it is answered. Throws
     * {@link OutboundCallException} when Veloquix did not start the call, or could not be reached.
     */
    public StartedCall start(OutboundCall call) {
        Objects.requireNonNull(call, "call");
        if (isBlank(call.to()) || isBlank(call.from())) {
            throw new OutboundCallException(
                    "to and from are both required: the number to call, and the bot's number to call from.");
        }

        ObjectNode body = Json.WIRE.createObjectNode()
                .put("to", call.to())
                .put("from", call.from())
                .put("timeout", (int) call.timeout().toSeconds())
                .put("useAMD", call.detectAnsweringMachine());
        if (!isBlank(call.actionName())) {
            body.put("name", call.actionName());
        }

        String json = body.toString();

        CallTransport.Response response = post(json, false);
        if (response.status() == 401) {
            // The token may have been revoked or outlived its welcome: once more with a new one.
            response = post(json, true);
        }

        int status = response.status();
        String text = response.body();

        switch (status) {
            case 200, 202 -> {
                JsonNode started = parse(text);
                String conversation = words(started, "conversationId");
                if (conversation == null || conversation.isEmpty()) {
                    throw new OutboundCallException("Veloquix answered without a conversation.", status);
                }

                return new StartedCall(conversation, words(started, "connectionId"));
            }
            case 400 -> throw new OutboundCallException("Veloquix did not start the call (400): " + clip(text), 400);
            case 401 -> throw new OutboundCallException(
                    "Veloquix refused the application's token (401). Check the client id and secret.", 401);
            case 403 -> throw new OutboundCallException(
                    "Veloquix refused the call (403): the client id and secret belong to a different application "
                            + "than accountId and applicationId name.",
                    403);
            case 503 -> throw new OutboundCallException(
                    "Veloquix could not start the call right now (503). Try again shortly.", 503);
            default -> throw new OutboundCallException("Starting the call failed (" + status + "): " + clip(text), status);
        }
    }

    private CallTransport.Response post(String json, boolean fresh) {
        Map<String, String> headers = Map.of(
                "Content-Type", "application/json",
                "Accept", "application/json",
                "Authorization", "Bearer " + bearer(fresh));
        return send(url, headers, json);
    }

    private String bearer(boolean fresh) {
        if (tokenProvider != null) {
            return tokenProvider.get();
        }

        synchronized (tokenLock) {
            if (!fresh && token != null && tokenExpires.isAfter(Instant.now())) {
                return token;
            }

            token = null;
            String form = "grant_type=client_credentials"
                    + "&client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                    + "&client_secret=" + URLEncoder.encode(clientSecret, StandardCharsets.UTF_8);
            Map<String, String> headers = Map.of(
                    "Content-Type", "application/x-www-form-urlencoded",
                    "Accept", "application/json");
            CallTransport.Response response = send(authority + "/connect/token", headers, form);

            JsonNode granted = parse(response.body());
            String issued = words(granted, "access_token");
            if (response.status() != 200 || issued == null || issued.isEmpty()) {
                String why = words(granted, "error_description");
                if (why == null) {
                    why = words(granted, "error");
                }

                if (why == null) {
                    why = clip(response.body());
                }

                throw new OutboundCallException(
                        "Veloquix would not issue a token for the application (" + response.status() + "): " + why,
                        response.status());
            }

            double seconds = granted.path("expires_in").isNumber() ? granted.path("expires_in").asDouble() : 300;
            // Renewed a minute early, so a token is never used in its last moments.
            token = issued;
            tokenExpires = Instant.now().plusMillis((long) (Math.max(seconds - 60, 0) * 1000));
            return issued;
        }
    }

    private CallTransport.Response send(String target, Map<String, String> headers, String body) {
        try {
            return transport.post(target, headers, body);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw unreachable(target, interrupted);
        } catch (IOException failure) {
            throw unreachable(target, failure);
        }
    }

    private static OutboundCallException unreachable(String target, Exception failure) {
        URI address = URI.create(target);
        String origin = address.getScheme() + "://" + address.getAuthority();
        return new OutboundCallException(
                "Veloquix could not be reached at " + origin + ": " + failure.getMessage(), null, failure);
    }

    private static CallTransport jdkTransport() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
        return (target, headers, body) -> {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(target))
                    .timeout(TIMEOUT)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            headers.forEach(request::header);
            HttpResponse<String> response =
                    client.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new CallTransport.Response(response.statusCode(), response.body());
        };
    }

    // The answer as a JSON object, or null when it is anything else.
    private static JsonNode parse(String text) {
        try {
            JsonNode parsed = isBlank(text) ? null : Json.WIRE.readTree(text);
            return parsed != null && parsed.isObject() ? parsed : null;
        } catch (JsonProcessingException notJson) {
            return null;
        }
    }

    // The property's text, or null when the property is missing or is not a string.
    private static String words(JsonNode node, String property) {
        return node != null && node.path(property).isTextual() ? node.path(property).asText() : null;
    }

    private static String escape(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static String trimEnd(String value) {
        return value.replaceFirst("/+$", "");
    }

    private static String clip(String text) {
        String trimmed = text == null ? "" : text.strip();
        return trimmed.length() > 300 ? trimmed.substring(0, 300) : trimmed;
    }

    /** Collects the settings for an {@link OutboundCalls}; {@link #build()} checks them. */
    public static final class Builder {
        private String accountId;
        private String applicationId;
        private String clientId;
        private String clientSecret;
        private Supplier<String> tokenProvider;
        private String endpoint = DEFAULT_ENDPOINT;
        private String authority = DEFAULT_AUTHORITY;
        private CallTransport transport;

        private Builder() {
        }

        /** Your Veloquix account id. */
        public Builder accountId(String accountId) {
            this.accountId = accountId;
            return this;
        }

        /** Your bot's application id. */
        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /** Your application's client id, from the portal. */
        public Builder clientId(String clientId) {
            this.clientId = clientId;
            return this;
        }

        /** Your application's client secret. Keep it in your server's secret store. */
        public Builder clientSecret(String clientSecret) {
            this.clientSecret = clientSecret;
            return this;
        }

        /**
         * Instead of the client id and secret: your own way of getting an application token. It is asked
         * each time a token is needed.
         */
        public Builder tokenProvider(Supplier<String> tokenProvider) {
            this.tokenProvider = tokenProvider;
            return this;
        }

        /** Where calls are started. Leave this alone unless Veloquix tells you otherwise. */
        public Builder endpoint(String endpoint) {
            this.endpoint = endpoint;
            return this;
        }

        /** Where application tokens come from. Leave this alone unless Veloquix tells you otherwise. */
        public Builder authority(String authority) {
            this.authority = authority;
            return this;
        }

        // Replaces the HTTP client in tests.
        Builder transport(CallTransport transport) {
            this.transport = transport;
            return this;
        }

        /**
         * Builds the client. Throws {@link OutboundCallException} when the ids are missing, or the client
         * id and secret (or tokenProvider) are.
         */
        public OutboundCalls build() {
            return new OutboundCalls(this);
        }
    }
}
