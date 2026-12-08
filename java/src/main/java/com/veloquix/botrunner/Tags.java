package com.veloquix.botrunner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * The conversation's tags: short labels for reporting and searching, such as "billing" or "escalated".
 * Add and remove them freely; the SDK reports what changed with your response.
 */
public final class Tags implements Iterable<String> {
    private final List<String> original;
    private final List<String> current;

    Tags(List<String> original) {
        this.original = original == null ? List.of() : new ArrayList<>(original);
        this.current = new ArrayList<>(this.original.stream().distinct().toList());
    }

    /** How many tags the conversation has. */
    public int size() {
        return current.size();
    }

    /** Whether the conversation has the tag. */
    public boolean contains(String tag) {
        return current.contains(tag);
    }

    /** Adds a tag; adding one that is already there does nothing. */
    public void add(String tag) {
        if (tag != null && !tag.isBlank() && !current.contains(tag)) {
            current.add(tag);
        }
    }

    /** Removes a tag, and says whether it was there. */
    public boolean remove(String tag) {
        return current.remove(tag);
    }

    /** Goes through the tags in the order they were added. */
    @Override
    public Iterator<String> iterator() {
        return Collections.unmodifiableList(current).iterator();
    }

    List<String> added() {
        return current.stream().filter(tag -> !original.contains(tag)).toList();
    }

    // Every copy of a removed tag is named so none is left behind.
    List<String> removed() {
        return original.stream().filter(tag -> !current.contains(tag)).toList();
    }
}
