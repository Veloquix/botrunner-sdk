package com.veloquix.botrunner.actions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Your answer to an LlmToolCalls event: one result per call. The chat then continues. */
@JsonTypeName("LLMToolResults")
public final class LlmToolResults extends ConnectionAction<LlmToolResults> {
    @JsonProperty("chatName")
    private final String chatName;

    @JsonProperty("results")
    private List<ToolResult> results;

    /** Creates the llm tool results from its name, chat name and results. */
    public LlmToolResults(String name, String chatName, ToolResult... results) {
        super(name);
        this.chatName = chatName;
        this.results = new ArrayList<>(Arrays.asList(results));
    }

    /** Returns the name of the chat the results are for. */
    public String chatName() {
        return chatName;
    }

    /** Returns the results, one per call; the list can be changed in place. */
    public List<ToolResult> results() {
        return results;
    }
}
