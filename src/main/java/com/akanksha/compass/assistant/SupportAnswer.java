package com.akanksha.compass.assistant;

import com.akanksha.compass.ai.ToolCallLog;
import java.util.List;

public record SupportAnswer(
        String reply,
        List<Source> sources,
        List<ToolCallLog.Entry> toolCalls,
        String engine) {

    public record Source(int number, String title, String snippet, double score) {
    }
}
