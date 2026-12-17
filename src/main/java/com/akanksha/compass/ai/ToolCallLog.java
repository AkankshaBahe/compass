package com.akanksha.compass.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Records the tool calls made during one question, so the API can show the user
 * that a tool really ran rather than asking them to trust a claim in the text.
 */
public class ToolCallLog {

    public record Entry(String tool, String arguments, String result) {
    }

    private final List<Entry> entries = new ArrayList<>();

    public void record(String tool, String arguments, String result) {
        entries.add(new Entry(tool, arguments, result));
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    public void clear() {
        entries.clear();
    }
}
