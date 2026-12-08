package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A menu option: the phone key that selects it and the spoken words that also do. */
public final class MenuOption {
    @JsonProperty("key")
    private final String key;

    @JsonProperty("keywords")
    private List<String> keywords;

    /** Creates the menu option from its key and keywords. */
    public MenuOption(String key, String... keywords) {
        this.key = key;
        this.keywords = new ArrayList<>(Arrays.asList(keywords));
    }

    /** Returns the phone key that selects the option. */
    public String key() {
        return key;
    }

    /** Returns the spoken words that also select it; the list can be changed in place. */
    public List<String> keywords() {
        return keywords;
    }
}
