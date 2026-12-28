package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.exception.TokenBudgetExceededException;
import com.smartllmgateway.optimizer.DuplicateTextOptimizer.Segment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Enforces a hard maxInputTokens budget by trimming unprotected prose while never cutting:
 * <ul>
 *   <li>systemPrompt or original system role instructions</li>
 *   <li>[IMPORTANT] / IMPORTANT: / REQUIREMENT: messages and paragraphs</li>
 *   <li>fenced code blocks (```...``` or ~~~...~~~)</li>
 *   <li>the user's latest prompt/question</li>
 * </ul>
 * Throws {@link TokenBudgetExceededException} if the input still exceeds the budget after trimming.
 */
@Component
public class TokenBudgetTrimmer {

    private final TokenCountingService tokenCountingService;
    private final DuplicateTextOptimizer duplicateTextOptimizer;
    private final DocumentOptimizer documentOptimizer;

    public TokenBudgetTrimmer(
            TokenCountingService tokenCountingService,
            DuplicateTextOptimizer duplicateTextOptimizer,
            DocumentOptimizer documentOptimizer) {
        this.tokenCountingService = tokenCountingService;
        this.duplicateTextOptimizer = duplicateTextOptimizer;
        this.documentOptimizer = documentOptimizer;
    }

    public BudgetTrimResult trimToBudget(
            String systemPrompt,
            List<ChatMessage> history,
            int generatedSummaryIndex,
            List<String> documents,
            String context,
            String userPrompt,
            String model,
            Integer maxInputTokens) {

        List<ChatMessage> workingHistory = new ArrayList<>(history != null ? history : List.of());
        List<String> workingDocs = new ArrayList<>(documents != null ? documents : List.of());
        String workingContext = context;
        int summaryIdx = generatedSummaryIndex;

        int initialTokens = count(systemPrompt, workingHistory, workingDocs, workingContext, userPrompt, model);
        if (maxInputTokens == null || maxInputTokens <= 0 || initialTokens <= maxInputTokens) {
            return new BudgetTrimResult(workingHistory, workingDocs, workingContext, false, initialTokens);
        }

        int currentTokens = initialTokens;

        // 1. Drop lowest-relevance document sections containing no code blocks or protected markers
        if (currentTokens > maxInputTokens && !workingDocs.isEmpty()) {
            final List<String> docsForRanking = workingDocs;
            List<Integer> droppableIndices = new ArrayList<>();
            for (int i = 0; i < docsForRanking.size(); i++) {
                String doc = docsForRanking.get(i);
                if (doc != null && !hasProtectedContent(doc)) {
                    droppableIndices.add(i);
                }
            }
            droppableIndices.sort(
                    Comparator.<Integer>comparingDouble(idx -> documentOptimizer.scoreRelevance(docsForRanking.get(idx), userPrompt))
                            .thenComparing(Comparator.reverseOrder())
            );

            boolean[] removed = new boolean[workingDocs.size()];
            for (int dropIdx : droppableIndices) {
                removed[dropIdx] = true;
                List<String> candidateDocs = filterRemoved(workingDocs, removed);
                currentTokens = count(systemPrompt, workingHistory, candidateDocs, workingContext, userPrompt, model);
                if (currentTokens <= maxInputTokens) {
                    workingDocs = candidateDocs;
                    return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
                }
            }
            workingDocs = filterRemoved(workingDocs, removed);
        }

        // 2. Trim unprotected prose paragraphs in context (preserving code blocks and [IMPORTANT] blocks)
        if (currentTokens > maxInputTokens && workingContext != null && !workingContext.isBlank()) {
            final List<ChatMessage> hSnapshot = workingHistory;
            final List<String> dSnapshot = workingDocs;
            workingContext = trimUnprotectedProseText(
                    workingContext,
                    maxInputTokens,
                    candidate -> count(systemPrompt, hSnapshot, dSnapshot, candidate, userPrompt, model)
            );
            if (workingContext.isBlank()) {
                workingContext = null;
            }
            currentTokens = count(systemPrompt, workingHistory, workingDocs, workingContext, userPrompt, model);
            if (currentTokens <= maxInputTokens) {
                return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
            }
        }

        // 3. Trim unprotected prose inside remaining document items while keeping code blocks and [IMPORTANT] intact
        if (currentTokens > maxInputTokens && !workingDocs.isEmpty()) {
            final List<String> docsForTrim = workingDocs;
            List<Integer> trimOrder = new ArrayList<>(docsForTrim.size());
            for (int i = 0; i < docsForTrim.size(); i++) {
                trimOrder.add(i);
            }
            trimOrder.sort(
                    Comparator.<Integer>comparingDouble(idx -> documentOptimizer.scoreRelevance(docsForTrim.get(idx), userPrompt))
                            .thenComparing(Comparator.reverseOrder())
            );

            for (int idx : trimOrder) {
                String doc = workingDocs.get(idx);
                if (doc == null || doc.isBlank()) {
                    continue;
                }
                final List<ChatMessage> hSnapshot = workingHistory;
                final String cSnapshot = workingContext;
                final int targetIdx = idx;
                final List<String> dSnapshot = workingDocs;
                String trimmedDoc = trimUnprotectedProseText(
                        doc,
                        maxInputTokens,
                        candidate -> count(systemPrompt, hSnapshot, replaceAt(dSnapshot, targetIdx, candidate), cSnapshot, userPrompt, model)
                );
                workingDocs.set(idx, trimmedDoc);
                currentTokens = count(systemPrompt, workingHistory, compactNonBlank(workingDocs), workingContext, userPrompt, model);
                if (currentTokens <= maxInputTokens) {
                    workingDocs = compactNonBlank(workingDocs);
                    return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
                }
            }
            workingDocs = compactNonBlank(workingDocs);
        }

        // 4. Drop auto-generated [Summary] history message (never original system messages)
        if (currentTokens > maxInputTokens && summaryIdx >= 0 && summaryIdx < workingHistory.size()) {
            workingHistory.remove(summaryIdx);
            summaryIdx = -1;
            currentTokens = count(systemPrompt, workingHistory, workingDocs, workingContext, userPrompt, model);
            if (currentTokens <= maxInputTokens) {
                return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
            }
        }

        // 5. Trim unprotected history turns from oldest to newest (preserving system, [IMPORTANT], and code blocks)
        if (currentTokens > maxInputTokens && !workingHistory.isEmpty()) {
            int i = 0;
            while (i < workingHistory.size() && currentTokens > maxInputTokens) {
                ChatMessage msg = workingHistory.get(i);
                if (msg == null || isProtectedHistoryMessage(msg)) {
                    i++;
                    continue;
                }
                if (containsCodeFenceSegment(msg.content())) {
                    final int targetIdx = i;
                    final List<ChatMessage> hSnapshot = workingHistory;
                    final List<String> dSnapshot = workingDocs;
                    final String cSnapshot = workingContext;
                    String trimmedMsg = trimUnprotectedProseText(
                            msg.content(),
                            maxInputTokens,
                            candidate -> count(
                                    systemPrompt,
                                    replaceHistoryAt(hSnapshot, targetIdx, new ChatMessage(msg.role(), candidate)),
                                    dSnapshot, cSnapshot, userPrompt, model
                            )
                    );
                    workingHistory.set(i, new ChatMessage(msg.role(), trimmedMsg));
                    i++;
                } else {
                    workingHistory.remove(i);
                }
                currentTokens = count(systemPrompt, workingHistory, workingDocs, workingContext, userPrompt, model);
                if (currentTokens <= maxInputTokens) {
                    return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
                }
            }
        }

        // 6. Never cut protected content silently — reject with clear error
        if (currentTokens > maxInputTokens) {
            throw new TokenBudgetExceededException(currentTokens, maxInputTokens);
        }
        return new BudgetTrimResult(workingHistory, workingDocs, workingContext, true, currentTokens);
    }

    private String trimUnprotectedProseText(String text, int maxInputTokens, ToIntFunction<String> tokenCounter) {
        List<Segment> segments = duplicateTextOptimizer.splitCodeAndProse(text);
        List<Block> blocks = new ArrayList<>();
        for (Segment seg : segments) {
            if (seg.isCodeBlock()) {
                blocks.add(new Block(seg.content(), true));
            } else {
                String[] paragraphs = seg.content().split("\\r?\\n\\s*\\r?\\n");
                for (String para : paragraphs) {
                    String trimmed = para.trim();
                    if (!trimmed.isEmpty()) {
                        blocks.add(new Block(trimmed, ChatHistoryOptimizer.isImportantMessage(trimmed)));
                    }
                }
            }
        }

        String[] rendered = new String[blocks.size()];
        for (int i = 0; i < blocks.size(); i++) {
            rendered[i] = blocks.get(i).content();
        }

        for (int i = blocks.size() - 1; i >= 0; i--) {
            if (blocks.get(i).protectedBlock()) {
                continue;
            }
            String originalBlock = rendered[i];
            rendered[i] = null;
            int tokensAfterDrop = tokenCounter.applyAsInt(renderBlocks(rendered));
            if (tokensAfterDrop <= maxInputTokens) {
                String[] words = originalBlock.trim().split("\\s+");
                int best = 0;
                int lo = 1;
                int hi = words.length - 1;
                while (lo <= hi) {
                    int mid = (lo + hi) >>> 1;
                    rendered[i] = String.join(" ", Arrays.copyOf(words, mid)) + "...";
                    int candidateTokens = tokenCounter.applyAsInt(renderBlocks(rendered));
                    if (candidateTokens <= maxInputTokens) {
                        best = mid;
                        lo = mid + 1;
                    } else {
                        hi = mid - 1;
                    }
                }
                rendered[i] = best > 0 ? String.join(" ", Arrays.copyOf(words, best)) + "..." : null;
                return renderBlocks(rendered);
            }
        }
        return renderBlocks(rendered);
    }

    private boolean hasProtectedContent(String text) {
        return containsCodeFenceSegment(text) || ChatHistoryOptimizer.isImportantMessage(text);
    }

    private boolean isProtectedHistoryMessage(ChatMessage msg) {
        return "system".equalsIgnoreCase(msg.role()) || ChatHistoryOptimizer.isImportantMessage(msg.content());
    }

    private boolean containsCodeFenceSegment(String text) {
        if (text == null || text.isBlank() || !duplicateTextOptimizer.containsCodeFence(text)) {
            return false;
        }
        for (Segment seg : duplicateTextOptimizer.splitCodeAndProse(text)) {
            if (seg.isCodeBlock()) {
                return true;
            }
        }
        return false;
    }

    private List<String> filterRemoved(List<String> docs, boolean[] removed) {
        List<String> kept = new ArrayList<>();
        for (int i = 0; i < docs.size(); i++) {
            if (!removed[i] && docs.get(i) != null && !docs.get(i).isBlank()) {
                kept.add(docs.get(i));
            }
        }
        return kept;
    }

    private List<String> compactNonBlank(List<String> docs) {
        List<String> kept = new ArrayList<>();
        for (String d : docs) {
            if (d != null && !d.isBlank()) {
                kept.add(d);
            }
        }
        return kept;
    }

    private List<String> replaceAt(List<String> docs, int idx, String replacement) {
        List<String> copy = new ArrayList<>(docs.size());
        for (int i = 0; i < docs.size(); i++) {
            String val = (i == idx) ? replacement : docs.get(i);
            if (val != null && !val.isBlank()) {
                copy.add(val);
            }
        }
        return copy;
    }

    private List<ChatMessage> replaceHistoryAt(List<ChatMessage> history, int idx, ChatMessage replacement) {
        List<ChatMessage> copy = new ArrayList<>(history);
        copy.set(idx, replacement);
        return copy;
    }

    private String renderBlocks(String[] rendered) {
        StringBuilder sb = new StringBuilder();
        for (String part : rendered) {
            if (part != null && !part.isBlank()) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private int count(
            String systemPrompt,
            List<ChatMessage> history,
            List<String> documents,
            String context,
            String userPrompt,
            String model) {
        return tokenCountingService.countPromptTokens(systemPrompt, history, documents, context, userPrompt, model);
    }

    private record Block(String content, boolean protectedBlock) {
    }

    public record BudgetTrimResult(
            List<ChatMessage> history,
            List<String> documents,
            String context,
            boolean trimmed,
            int finalTokens
    ) {
    }
}
