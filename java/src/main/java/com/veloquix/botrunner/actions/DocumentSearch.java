package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Lets the model search a document collection. Set the collection name, search tags, or both. */
@JsonTypeName("RAG")
public final class DocumentSearch extends Tool {
    @JsonProperty("collectionName")
    private String collectionName;

    @JsonProperty("searchTags")
    private List<String> searchTags;

    /** Creates the document search from its name and description. */
    public DocumentSearch(String name, String description) {
        super(name, description);
    }

    /** Returns the name of the collection to search. */
    public String collectionName() {
        return collectionName;
    }

    /** Sets the name of the collection to search. */
    public DocumentSearch collectionName(String value) {
        this.collectionName = value;
        return this;
    }

    /** Returns the tags that narrow the search; null when not set. */
    public List<String> searchTags() {
        return searchTags;
    }

    /** Sets the tags that narrow the search. */
    public DocumentSearch searchTags(String... values) {
        this.searchTags = new ArrayList<>(Arrays.asList(values));
        return this;
    }
}
