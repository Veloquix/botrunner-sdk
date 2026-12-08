package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Fires when any of the keywords is heard as a whole word or phrase. */
@JsonTypeName("KeywordTrigger")
public final class KeywordTrigger extends Trigger {
    @JsonProperty("keywords")
    private List<String> keywords;

    /** Creates the keyword trigger from its name and keywords. */
    public KeywordTrigger(String name, String... keywords) {
        super(name);
        this.keywords = new ArrayList<>(Arrays.asList(keywords));
    }

    /** Returns the keywords to listen for; the list can be changed in place. */
    public List<String> keywords() {
        return keywords;
    }
}
