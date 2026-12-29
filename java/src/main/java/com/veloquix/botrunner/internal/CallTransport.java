package com.veloquix.botrunner.internal;

import java.io.IOException;
import java.util.Map;

/** Sends one POST to Veloquix and returns what came back, whatever the status. */
@FunctionalInterface
public interface CallTransport {
    Response post(String url, Map<String, String> headers, String body) throws IOException, InterruptedException;

    /** An answer from Veloquix: the HTTP status and the body as text. */
    record Response(int status, String body) {
    }
}
