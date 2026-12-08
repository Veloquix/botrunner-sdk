package com.veloquix.botrunner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.veloquix.botrunner.internal.Caller;
import com.veloquix.botrunner.internal.KeyFetcher;
import com.veloquix.botrunner.internal.TokenValidator;
import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.BiPredicate;

/**
 * Handles webhook calls from BotRunner without depending on a web framework: checks the caller, runs
 * your handler, and produces the reply. Build one at startup and call {@link #process} from anything
 * that can receive an HTTP POST, or use {@link #httpHandler} with the JDK's built-in HTTP server.
 */
public final class BotRunner {
    private static final Logger LOG = System.getLogger("com.veloquix.botrunner");

    private final MessageCatalog messages;
    private final TokenValidator tokens;

    private BotRunner(Builder builder) {
        if (builder.authorize == null && (isBlank(builder.accountId) || isBlank(builder.applicationId))) {
            throw new BotRunnerException("Set accountId and applicationId (or authorize) before starting the bot.");
        }

        if (!isHttps(builder.authority)) {
            throw new BotRunnerException("Authority must be an https URL.");
        }

        String accountId = builder.accountId;
        String applicationId = builder.applicationId;
        BiPredicate<String, String> accepts = builder.authorize != null
                ? builder.authorize
                : (account, application) -> accountId.equalsIgnoreCase(account) && applicationId.equalsIgnoreCase(application);

        this.messages = builder.messages;
        this.tokens = new TokenValidator(builder.authority, accepts, builder.keyFetcher);
    }

    /** Starts describing how the SDK recognizes calls from BotRunner that are meant for your bot. */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Processes one call. Pass the request's {@code Authorization} header and its body. Returns 401 when
     * the caller is not BotRunner or the call is for another bot, 400 when the body is unreadable, and 200
     * with the reply otherwise. Exceptions from your handler are not caught.
     */
    public WebhookResult process(String authorizationHeader, InputStream body, BotHandler handler) throws Exception {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(handler, "handler");

        Caller caller = tokens.validate(authorizationHeader);
        return caller == null ? new WebhookResult(401, null) : answer(caller, body.readAllBytes(), handler);
    }

    /** Processes one call whose body has already been read; see {@link #process(String, InputStream, BotHandler)}. */
    public WebhookResult process(String authorizationHeader, byte[] body, BotHandler handler) throws Exception {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(handler, "handler");

        Caller caller = tokens.validate(authorizationHeader);
        return caller == null ? new WebhookResult(401, null) : answer(caller, body, handler);
    }

    /** Processes one call whose body has already been read as text; see {@link #process(String, InputStream, BotHandler)}. */
    public WebhookResult process(String authorizationHeader, String body, BotHandler handler) throws Exception {
        Objects.requireNonNull(body, "body");
        return process(authorizationHeader, body.getBytes(StandardCharsets.UTF_8), handler);
    }

    /**
     * Wraps your bot as a handler for the JDK's built-in HTTP server, e.g.
     * {@code server.createContext("/botrunner", bot.httpHandler(handler))}. Anything but a POST is answered
     * with 405. An exception from your handler is logged and answered with 500.
     */
    public HttpHandler httpHandler(BotHandler handler) {
        Objects.requireNonNull(handler, "handler");
        return exchange -> {
            try (exchange) {
                serve(exchange, handler);
            }
        };
    }

    private void serve(HttpExchange exchange, BotHandler handler) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "POST");
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        WebhookResult result;
        try {
            result = process(exchange.getRequestHeaders().getFirst("Authorization"), exchange.getRequestBody(), handler);
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            LOG.log(Level.ERROR, "The bot failed while handling a BotRunner webhook call.", ex);
            exchange.sendResponseHeaders(500, -1);
            return;
        }

        if (result.body() == null) {
            exchange.sendResponseHeaders(result.statusCode(), -1);
            return;
        }

        byte[] reply = result.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", WebhookResult.CONTENT_TYPE);
        exchange.sendResponseHeaders(result.statusCode(), reply.length);
        exchange.getResponseBody().write(reply);
    }

    private WebhookResult answer(Caller caller, byte[] body, BotHandler handler) throws Exception {
        Conversation conversation;
        try {
            conversation = Conversation.parse(body, caller.accountId(), caller.applicationId(), messages);
        } catch (JsonProcessingException | BotRunnerException ex) {
            LOG.log(Level.WARNING, "BotRunner webhook refused: the request body could not be read.", ex);
            return new WebhookResult(400, null);
        }

        handler.handle(conversation);
        return new WebhookResult(200, conversation.toResponseJson());
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static boolean isHttps(String authority) {
        try {
            URI uri = new URI(authority == null ? "" : authority);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    /** Collects the settings for a {@link BotRunner}; {@link #build()} checks them. */
    public static final class Builder {
        private String accountId;
        private String applicationId;
        private BiPredicate<String, String> authorize;
        private String authority = "https://auth.veloquix.com/";
        private MessageCatalog messages = new MessageCatalog();
        private KeyFetcher keyFetcher;

        private Builder() {
        }

        /** Your Veloquix account id. Calls for any other account are refused. */
        public Builder accountId(String accountId) {
            this.accountId = accountId;
            return this;
        }

        /** Your bot's application id. Calls for any other application are refused. */
        public Builder applicationId(String applicationId) {
            this.applicationId = applicationId;
            return this;
        }

        /**
         * Decides which calls to accept when one endpoint serves several bots: receives the call's account
         * id and application id and returns true to accept it. Replaces the two fixed ids.
         */
        public Builder authorize(BiPredicate<String, String> authorize) {
            this.authorize = authorize;
            return this;
        }

        /** Who issues BotRunner's credentials. Leave this alone unless Veloquix tells you otherwise. */
        public Builder authority(String authority) {
            this.authority = authority;
            return this;
        }

        /** The bot's wording by key and language; see {@link Conversation#text(String)}. */
        public Builder messages(MessageCatalog messages) {
            this.messages = messages != null ? messages : new MessageCatalog();
            return this;
        }

        // Replaces the HTTP download of the signing keys in tests.
        Builder keyFetcher(KeyFetcher keyFetcher) {
            this.keyFetcher = keyFetcher;
            return this;
        }

        /** Builds the bot runner. Throws when the ids (or authorize) are missing or the authority is not https. */
        public BotRunner build() {
            return new BotRunner(this);
        }
    }
}
