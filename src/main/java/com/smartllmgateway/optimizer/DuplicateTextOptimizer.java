package com.smartllmgateway.optimizer;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Technique C: Duplicate Text Removal.
 * Removes repeated paragraphs and consecutive duplicate prose lines while strictly
 * preserving fenced code blocks (```...``` or ~~~...~~~) and their indentation/formatting.
 */
@Component
public class DuplicateTextOptimizer {

    public DeduplicationResult deduplicateText(String input) {
        if (input == null || input.isEmpty()) {
            return new DeduplicationResult(input, 0);
        }

        List<Segment> segments = splitCodeAndProse(input);
        Set<String> seenParagraphFingerprints = new HashSet<>();
        StringBuilder output = new StringBuilder();
        int removedCount = 0;

        for (Segment segment : segments) {
            if (segment.isCodeBlock()) {
                appendSegment(output, segment.content());
                continue;
            }

            String[] paragraphs = segment.content().split("\\r?\\n\\s*\\r?\\n");
            List<String> keptParagraphs = new ArrayList<>();

            for (String paragraph : paragraphs) {
                String trimmed = paragraph.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                String dedupedLinesParagraph = removeConsecutiveDuplicateLines(trimmed);
                String fingerprint = normalizeForComparison(dedupedLinesParagraph);
                if (seenParagraphFingerprints.add(fingerprint)) {
                    keptParagraphs.add(dedupedLinesParagraph);
                } else {
                    removedCount++;
                }
            }

            if (!keptParagraphs.isEmpty()) {
                appendSegment(output, String.join("\n\n", keptParagraphs));
            }
        }

        return new DeduplicationResult(output.toString(), removedCount);
    }

    public DeduplicationListResult deduplicateList(List<String> items) {
        if (items == null || items.isEmpty()) {
            return new DeduplicationListResult(List.of(), 0);
        }

        Set<String> seenGlobal = new HashSet<>();
        List<String> cleanedList = new ArrayList<>();
        int removedTotal = 0;

        for (String item : items) {
            if (item == null || item.isBlank()) {
                continue;
            }
            DeduplicationResult single = deduplicateText(item);
            removedTotal += single.duplicatesRemoved();
            String cleaned = single.cleanedText();
            if (cleaned == null || cleaned.isBlank()) {
                continue;
            }
            // Also deduplicate identical whole non-code chunks across multiple documents
            if (!containsCodeFence(cleaned)) {
                String fp = normalizeForComparison(cleaned);
                if (!seenGlobal.add(fp)) {
                    removedTotal++;
                    continue;
                }
            }
            cleanedList.add(cleaned);
        }

        return new DeduplicationListResult(cleanedList, removedTotal);
    }

    public List<Segment> splitCodeAndProse(String input) {
        List<Segment> segments = new ArrayList<>();
        String[] lines = input.replace("\r\n", "\n").split("\n", -1);
        StringBuilder buffer = new StringBuilder();
        boolean inCodeBlock = false;
        String activeFence = "";

        for (String line : lines) {
            String trimmed = line.trim();
            if (!inCodeBlock && (trimmed.startsWith("```") || trimmed.startsWith("~~~"))) {
                if (buffer.length() > 0) {
                    segments.add(new Segment(false, buffer.toString()));
                    buffer.setLength(0);
                }
                inCodeBlock = true;
                activeFence = trimmed.substring(0, 3);
                buffer.append(line);
                continue;
            }

            if (inCodeBlock) {
                buffer.append('\n').append(line);
                if (trimmed.startsWith(activeFence)) {
                    segments.add(new Segment(true, buffer.toString()));
                    buffer.setLength(0);
                    inCodeBlock = false;
                    activeFence = "";
                }
                continue;
            }

            if (buffer.length() > 0) {
                buffer.append('\n');
            }
            buffer.append(line);
        }

        if (buffer.length() > 0) {
            segments.add(new Segment(inCodeBlock, buffer.toString()));
        }
        return segments;
    }

    private String removeConsecutiveDuplicateLines(String paragraph) {
        String[] lines = paragraph.split("\n");
        if (lines.length <= 1) {
            return paragraph;
        }
        StringBuilder sb = new StringBuilder();
        String prevNorm = null;
        for (String line : lines) {
            String currentNorm = normalizeForComparison(line);
            if (!currentNorm.isEmpty() && currentNorm.equals(prevNorm)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line);
            prevNorm = currentNorm;
        }
        return sb.toString();
    }

    private String normalizeForComparison(String text) {
        return text.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    public boolean containsCodeFence(String text) {
        return text != null && (text.contains("```") || text.contains("~~~"));
    }

    private void appendSegment(StringBuilder out, String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        if (out.length() > 0) {
            out.append("\n\n");
        }
        out.append(text);
    }

    public record Segment(boolean isCodeBlock, String content) {
    }

    public record DeduplicationResult(String cleanedText, int duplicatesRemoved) {
    }

    public record DeduplicationListResult(List<String> cleanedItems, int duplicatesRemoved) {
    }
}
