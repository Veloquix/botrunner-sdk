package com.veloquix.botrunner;

import java.util.HashMap;
import java.util.Map;

/**
 * The bot's wording, by message key and language, so one bot can serve several languages. Fill it once
 * at startup and read from it with {@link Conversation#text(String)}.
 */
public final class MessageCatalog {
    private final Map<String, Map<String, String>> messages = new HashMap<>();

    /** Creates an empty catalog. */
    public MessageCatalog() {
    }

    /** Adds or replaces the wording of one message in one language. */
    public MessageCatalog add(String key, String languageCode, String text) {
        messages.computeIfAbsent(key, unused -> new HashMap<>()).put(languageCode, text);
        return this;
    }

    /** Adds or replaces one message in several languages at once, keyed by language code. */
    public MessageCatalog add(String key, Map<String, String> textByLanguage) {
        textByLanguage.forEach((languageCode, text) -> add(key, languageCode, text));
        return this;
    }

    /** The wording of a message in a language, or null when there is none. */
    public String find(String key, String languageCode) {
        Map<String, String> byLanguage = messages.get(key);
        return byLanguage == null ? null : byLanguage.get(languageCode);
    }
}
