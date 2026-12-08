package com.veloquix.botrunner;

/**
 * What to send back to BotRunner: an HTTP status and, on success, a JSON body. The body is null when
 * there is nothing to send.
 */
public record WebhookResult(int statusCode, String body) {
    /** The content type to send the body with. */
    public static final String CONTENT_TYPE = "application/json";
}
