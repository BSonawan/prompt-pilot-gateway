package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Technique A: Chat History Optimization.
 * Preserves all system instructions, important tagged messages, and the most recent N turns,
 * while compressing older turns into a compact summary only when compression reduces size.
 */
@Component
public class ChatHistoryOptimizer {

    private static final int MAX_SNIPPET_LENGTH = 48;

    public HistoryOptimizationOutput optimize(List<ChatMessage> history, int keepRecentMessages) {
        if (history == null || history.isEmpty()) {
            return new HistoryOptimizationOutput(List.of(), 0, 0, -1);
        }

        List<ChatMessage> systemMessages = new ArrayList<>();
        List<ChatMessage> nonSystemMessages = new ArrayList<>();

        for (ChatMessage msg : history) {
            if (msg == null || msg.content() == null || msg.content().isBlank()) {
                continue;
            }
            if ("system".equalsIgnoreCase(msg.role())) {
                systemMessages.add(msg);
            } else {
                nonSystemMessages.add(msg);
            }
        }

        int totalInputCount = systemMessages.size() + nonSystemMessages.size();
        int keepCount = Math.max(0, keepRecentMessages);

        if (nonSystemMessages.size() <= keepCount) {
            List<ChatMessage> combined = new ArrayList<>(systemMessages);
            combined.addAll(nonSystemMessages);
            return new HistoryOptimizationOutput(combined, totalInputCount, combined.size(), -1);
        }

        int splitIndex = nonSystemMessages.size() - keepCount;
        List<ChatMessage> olderTurns = nonSystemMessages.subList(0, splitIndex);
        List<ChatMessage> recentTurns = nonSystemMessages.subList(splitIndex, nonSystemMessages.size());

        List<ChatMessage> preservedImportant = new ArrayList<>();
        List<String> summaryPoints = new ArrayList<>();
        int droppedTurnsChars = 0;

        for (ChatMessage oldMsg : olderTurns) {
            if (isImportantMessage(oldMsg.content())) {
                preservedImportant.add(oldMsg);
            } else {
                droppedTurnsChars += oldMsg.content().length() + 12;
                if (!isLowSignalFiller(oldMsg)) {
                    String roleTag = "user".equalsIgnoreCase(oldMsg.role()) ? "U" : "A";
                    summaryPoints.add(roleTag + ":" + compactSnippet(oldMsg.content()));
                }
            }
        }

        List<ChatMessage> optimized = new ArrayList<>(systemMessages);
        optimized.addAll(preservedImportant);

        int summaryMessageIndex = -1;
        if (!summaryPoints.isEmpty()) {
            // Keep at most 2 concise summary points to guarantee substantial compression
            List<String> topPoints = summaryPoints.size() > 2
                    ? summaryPoints.subList(summaryPoints.size() - 2, summaryPoints.size())
                    : summaryPoints;
            String summary = "[Summary] " + String.join("; ", topPoints);
            if (summary.length() < droppedTurnsChars) {
                summaryMessageIndex = optimized.size();
                optimized.add(new ChatMessage("system", summary));
            }
        }

        optimized.addAll(recentTurns);
        return new HistoryOptimizationOutput(optimized, totalInputCount, optimized.size(), summaryMessageIndex);
    }

    public static boolean isImportantMessage(String content) {
        if (content == null || content.isBlank()) {
            return false;
        }
        String upper = content.toUpperCase(Locale.ROOT);
        return upper.contains("[IMPORTANT]") || upper.contains("IMPORTANT:") || upper.contains("REQUIREMENT:");
    }

    private boolean isLowSignalFiller(ChatMessage msg) {
        String text = msg.content().trim().toLowerCase(Locale.ROOT);
        if (text.length() <= 18 && ("assistant".equalsIgnoreCase(msg.role()) || text.startsWith("hi") || text.startsWith("hello"))) {
            return true;
        }
        return "assistant".equalsIgnoreCase(msg.role())
                && (text.startsWith("welcome!") || text.startsWith("sure") || text.startsWith("yes, i will") || text.startsWith("understood"));
    }

    private String compactSnippet(String content) {
        String singleLine = content.replaceAll("\\s+", " ").trim();
        if (singleLine.length() <= MAX_SNIPPET_LENGTH) {
            return singleLine;
        }
        return singleLine.substring(0, MAX_SNIPPET_LENGTH - 3).trim() + "...";
    }

    public record HistoryOptimizationOutput(
            List<ChatMessage> optimizedHistory,
            int originalCount,
            int optimizedCount,
            int summaryMessageIndex
    ) {
    }
}
