package com.veloquix.botrunner;

import java.nio.charset.StandardCharsets;

/** A file attached to the application: its path, content type and bytes. */
public record BotFile(String path, String contentType, byte[] content) {
    /** The content decoded as UTF-8 text. */
    public String asText() {
        return new String(content, StandardCharsets.UTF_8);
    }
}
