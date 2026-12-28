package com.smartllmgateway.optimizer;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Technique B: Document Optimization.
 * Splits documents into logical sections (keeping headings and their attached code blocks
 * together as unified sections), scores each section against the user's question, and
 * retains only relevant sections.
 */
@Component
public class DocumentOptimizer {

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "a", "an", "is", "are", "was", "were", "be", "been", "to", "of",
            "and", "or", "in", "on", "for", "with", "that", "this", "it", "as", "by",
            "how", "what", "why", "when", "where", "which", "who", "do", "does", "can",
            "you", "me", "my", "we", "our", "from", "about", "into", "using"
    );

    public DocumentOptimizationOutput optimize(
            List<String> documents,
            String question,
            int maxSections,
            double minScore) {

        if (documents == null || documents.isEmpty()) {
            return new DocumentOptimizationOutput(List.of(), 0, 0);
        }

        List<String> allSections = new ArrayList<>();
        for (String doc : documents) {
            if (doc != null && !doc.isBlank()) {
                allSections.addAll(splitIntoSections(doc));
            }
        }

        if (allSections.isEmpty()) {
            return new DocumentOptimizationOutput(List.of(), 0, 0);
        }

        Set<String> queryTerms = extractKeywords(question);
        if (queryTerms.isEmpty()) {
            int limit = Math.min(Math.max(1, maxSections), allSections.size());
            return new DocumentOptimizationOutput(
                    new ArrayList<>(allSections.subList(0, limit)),
                    allSections.size(),
                    limit
            );
        }

        List<ScoredSection> scored = new ArrayList<>(allSections.size());
        for (int i = 0; i < allSections.size(); i++) {
            String section = allSections.get(i);
            double score = scoreSection(section, queryTerms);
            scored.add(new ScoredSection(i, section, score));
        }

        List<ScoredSection> selected = scored.stream()
                .filter(s -> s.score() >= minScore && s.score() > 0.0)
                .sorted(Comparator.comparingDouble(ScoredSection::score).reversed())
                .limit(Math.max(1, maxSections))
                .sorted(Comparator.comparingInt(ScoredSection::originalIndex))
                .toList();

        if (selected.isEmpty()) {
            selected = scored.stream()
                    .filter(s -> s.score() > 0.0)
                    .max(Comparator.comparingDouble(ScoredSection::score))
                    .map(List::of)
                    .orElse(List.of());
        }

        List<String> selectedTexts = selected.stream().map(ScoredSection::text).toList();
        return new DocumentOptimizationOutput(selectedTexts, allSections.size(), selectedTexts.size());
    }

    /**
     * Splits a document into logical sections:
     * - When Markdown headings (# / ## / ###) are present outside code blocks, splits on headings
     *   so a heading, its prose explanation, and its attached code examples stay together.
     * - Otherwise splits on blank lines, while never detaching a fenced code block from the paragraph above it.
     */
    public List<String> splitIntoSections(String document) {
        List<String> sections = new ArrayList<>();
        String[] lines = document.replace("\r\n", "\n").split("\n", -1);
        boolean hasMarkdownHeadings = hasHeadingOutsideCodeFence(lines);

        StringBuilder current = new StringBuilder();
        boolean inCodeFence = false;
        String activeFence = "";

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();

            if (!inCodeFence && (trimmed.startsWith("```") || trimmed.startsWith("~~~"))) {
                inCodeFence = true;
                activeFence = trimmed.substring(0, 3);
                appendLine(current, line);
                continue;
            }

            if (inCodeFence) {
                appendLine(current, line);
                if (trimmed.startsWith(activeFence)) {
                    inCodeFence = false;
                    activeFence = "";
                }
                continue;
            }

            if (trimmed.startsWith("#")) {
                if (current.length() > 0) {
                    addIfNotBlank(sections, current.toString());
                    current.setLength(0);
                }
                appendLine(current, line);
                continue;
            }

            if (!hasMarkdownHeadings && trimmed.isEmpty()) {
                // Do not split if the next non-blank line opens a code fence belonging to this paragraph
                if (nextNonEmptyStartsCodeFence(lines, i + 1)) {
                    appendLine(current, line);
                    continue;
                }
                if (current.length() > 0) {
                    addIfNotBlank(sections, current.toString());
                    current.setLength(0);
                }
                continue;
            }

            appendLine(current, line);
        }

        if (current.length() > 0) {
            addIfNotBlank(sections, current.toString());
        }
        return sections;
    }

    private boolean hasHeadingOutsideCodeFence(String[] lines) {
        boolean inFence = false;
        String fence = "";
        for (String line : lines) {
            String trimmed = line.trim();
            if (!inFence && (trimmed.startsWith("```") || trimmed.startsWith("~~~"))) {
                inFence = true;
                fence = trimmed.substring(0, 3);
            } else if (inFence && trimmed.startsWith(fence)) {
                inFence = false;
                fence = "";
            } else if (!inFence && trimmed.startsWith("#")) {
                return true;
            }
        }
        return false;
    }

    private boolean nextNonEmptyStartsCodeFence(String[] lines, int startIdx) {
        for (int j = startIdx; j < lines.length; j++) {
            String t = lines[j].trim();
            if (!t.isEmpty()) {
                return t.startsWith("```") || t.startsWith("~~~");
            }
        }
        return false;
    }

    public double scoreRelevance(String section, String question) {
        Set<String> queryTerms = extractKeywords(question);
        if (queryTerms.isEmpty()) {
            return 0.0;
        }
        return scoreSection(section, queryTerms);
    }

    private double scoreSection(String section, Set<String> queryTerms) {
        List<String> sectionTokens = tokenize(section);
        if (sectionTokens.isEmpty()) {
            return 0.0;
        }
        Map<String, Integer> termCounts = new HashMap<>();
        for (String token : sectionTokens) {
            termCounts.merge(token, 1, Integer::sum);
        }

        int matchedDistinctTerms = 0;
        double weightedHits = 0.0;
        for (String q : queryTerms) {
            Integer count = termCounts.get(q);
            if (count != null && count > 0) {
                matchedDistinctTerms++;
                weightedHits += 1.0 + Math.log(1.0 + count);
            }
        }

        if (matchedDistinctTerms == 0) {
            return 0.0;
        }
        double coverage = (double) matchedDistinctTerms / queryTerms.size();
        double density = weightedHits / Math.sqrt(sectionTokens.size() + 4.0);
        return (coverage * 0.7) + (Math.min(1.0, density) * 0.3);
    }

    private Set<String> extractKeywords(String text) {
        return new HashSet<>(tokenize(text));
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", " ").trim();
        if (cleaned.isEmpty()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String word : cleaned.split("\\s+")) {
            if (word.length() > 1 && !STOP_WORDS.contains(word)) {
                tokens.add(word);
            }
        }
        return tokens;
    }

    private void appendLine(StringBuilder sb, String line) {
        if (sb.length() > 0) {
            sb.append('\n');
        }
        sb.append(line);
    }

    private void addIfNotBlank(List<String> sections, String text) {
        String trimmed = text.trim();
        if (!trimmed.isEmpty()) {
            sections.add(trimmed);
        }
    }

    private record ScoredSection(int originalIndex, String text, double score) {
    }

    public record DocumentOptimizationOutput(
            List<String> selectedSections,
            int originalSectionCount,
            int selectedSectionCount
    ) {
    }
}
