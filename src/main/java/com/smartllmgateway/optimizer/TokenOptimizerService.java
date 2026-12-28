package com.smartllmgateway.optimizer;

import com.smartllmgateway.dto.ChatMessage;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.OptimizationDetailsDto;
import com.smartllmgateway.dto.OptimizerConfigDto;
import com.smartllmgateway.optimizer.ChatHistoryOptimizer.HistoryOptimizationOutput;
import com.smartllmgateway.optimizer.DocumentOptimizer.DocumentOptimizationOutput;
import com.smartllmgateway.optimizer.DuplicateTextOptimizer.DeduplicationListResult;
import com.smartllmgateway.optimizer.DuplicateTextOptimizer.DeduplicationResult;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates all independently configurable token optimization techniques
 * and measures token usage at every stage using the model-compatible tokenizer.
 */
@Service
public class TokenOptimizerService {

    private final TokenCountingService tokenCountingService;
    private final OptimizerConfigManager configManager;
    private final ChatHistoryOptimizer chatHistoryOptimizer;
    private final DocumentOptimizer documentOptimizer;
    private final DuplicateTextOptimizer duplicateTextOptimizer;
    private final ResponseLengthOptimizer responseLengthOptimizer;
    private final TokenBudgetTrimmer tokenBudgetTrimmer;

    public TokenOptimizerService(
            TokenCountingService tokenCountingService,
            OptimizerConfigManager configManager,
            ChatHistoryOptimizer chatHistoryOptimizer,
            DocumentOptimizer documentOptimizer,
            DuplicateTextOptimizer duplicateTextOptimizer,
            ResponseLengthOptimizer responseLengthOptimizer,
            TokenBudgetTrimmer tokenBudgetTrimmer) {
        this.tokenCountingService = tokenCountingService;
        this.configManager = configManager;
        this.chatHistoryOptimizer = chatHistoryOptimizer;
        this.documentOptimizer = documentOptimizer;
        this.duplicateTextOptimizer = duplicateTextOptimizer;
        this.responseLengthOptimizer = responseLengthOptimizer;
        this.tokenBudgetTrimmer = tokenBudgetTrimmer;
    }

    public OptimizationResult optimize(ChatRequest request, String resolvedModel) {
        OptimizerConfigDto cfg = configManager.resolveEffectiveConfig(request);
        String tokenizerName = tokenCountingService.selectTokenizer(resolvedModel).name();

        String systemPrompt = request.systemPrompt();
        List<ChatMessage> history = request.history() != null ? request.history() : List.of();
        List<String> documents = request.documents() != null ? request.documents() : List.of();
        String context = request.context();
        String userPrompt = request.prompt();

        int originalTokens = tokenCountingService.countPromptTokens(
                systemPrompt, history, documents, context, userPrompt, resolvedModel
        );

        int origHistoryCount = history.size();
        int optHistoryCount = origHistoryCount;
        int origDocSections = countDocumentSections(documents);
        int selectedDocSections = origDocSections;
        int duplicateParagraphsRemoved = 0;

        int historyTokensSaved = 0;
        int documentTokensSaved = 0;
        int duplicateTokensSaved = 0;
        int responseLengthDelta = 0;
        int budgetTokensSaved = 0;
        int summaryMessageIndex = -1;
        Integer effectiveMaxOutputTokens = request.maxOutputTokens();

        boolean historyApplied = false;
        boolean docApplied = false;
        boolean dupApplied = false;
        boolean lengthApplied = false;
        List<String> notes = new ArrayList<>();

        int currentTokens = originalTokens;

        if (!cfg.optimizationEnabled()) {
            notes.add("Token optimizer disabled; original prompt forwarded unchanged.");
            return new OptimizationResult(
                    tokenizerName,
                    systemPrompt,
                    history,
                    documents,
                    context,
                    userPrompt,
                    effectiveMaxOutputTokens,
                    originalTokens,
                    originalTokens,
                    0,
                    0.0,
                    0,
                    0,
                    0,
                    0,
                    0,
                    false,
                    new OptimizationDetailsDto(
                            false, false, false, false, false,
                            origHistoryCount, origHistoryCount,
                            origDocSections, origDocSections,
                            0, effectiveMaxOutputTokens, notes
                    )
            );
        }

        // Technique A: Chat History Optimization
        if (cfg.chatHistoryOptimizationEnabled() && !history.isEmpty()) {
            HistoryOptimizationOutput out = chatHistoryOptimizer.optimize(history, cfg.keepRecentMessages());
            history = out.optimizedHistory();
            origHistoryCount = out.originalCount();
            optHistoryCount = out.optimizedCount();
            summaryMessageIndex = out.summaryMessageIndex();
            historyApplied = true;
            int afterHistoryTokens = tokenCountingService.countPromptTokens(
                    systemPrompt, history, documents, context, userPrompt, resolvedModel
            );
            historyTokensSaved = currentTokens - afterHistoryTokens;
            currentTokens = afterHistoryTokens;
        }

        // Technique B: Document Optimization
        if (cfg.documentOptimizationEnabled() && !documents.isEmpty()) {
            DocumentOptimizationOutput out = documentOptimizer.optimize(
                    documents, userPrompt, cfg.maxDocumentSections(), cfg.minDocumentSectionScore()
            );
            documents = out.selectedSections();
            origDocSections = out.originalSectionCount();
            selectedDocSections = out.selectedSectionCount();
            docApplied = true;
            int afterDocTokens = tokenCountingService.countPromptTokens(
                    systemPrompt, history, documents, context, userPrompt, resolvedModel
            );
            documentTokensSaved = currentTokens - afterDocTokens;
            currentTokens = afterDocTokens;
        }

        // Technique C: Duplicate Text Removal (preserving code blocks)
        if (cfg.duplicateRemovalEnabled()) {
            DeduplicationListResult docDedup = duplicateTextOptimizer.deduplicateList(documents);
            documents = docDedup.cleanedItems();
            duplicateParagraphsRemoved += docDedup.duplicatesRemoved();

            if (context != null && !context.isBlank()) {
                DeduplicationResult ctxDedup = duplicateTextOptimizer.deduplicateText(context);
                context = ctxDedup.cleanedText();
                duplicateParagraphsRemoved += ctxDedup.duplicatesRemoved();
            }

            if (userPrompt != null && !userPrompt.isBlank()) {
                DeduplicationResult promptDedup = duplicateTextOptimizer.deduplicateText(userPrompt);
                userPrompt = promptDedup.cleanedText();
                duplicateParagraphsRemoved += promptDedup.duplicatesRemoved();
            }

            dupApplied = true;
            int afterDupTokens = tokenCountingService.countPromptTokens(
                    systemPrompt, history, documents, context, userPrompt, resolvedModel
            );
            duplicateTokensSaved = currentTokens - afterDupTokens;
            currentTokens = afterDupTokens;
        }

        // Technique D: Response Length Control
        if (cfg.responseLengthControlEnabled()) {
            Integer overrideOrRequestMaxTokens =
                    (request.optimizerConfig() != null && request.optimizerConfig().maxOutputTokens() != null)
                            ? request.optimizerConfig().maxOutputTokens()
                            : request.maxOutputTokens();
            ResponseLengthOptimizer.ResponseLengthOutput out = responseLengthOptimizer.apply(
                    systemPrompt,
                    overrideOrRequestMaxTokens,
                    cfg.defaultMaxOutputTokens(),
                    cfg.appendConcisePromptInstruction()
            );
            systemPrompt = out.updatedSystemPrompt();
            effectiveMaxOutputTokens = out.effectiveMaxOutputTokens();
            lengthApplied = true;
            int afterLengthTokens = tokenCountingService.countPromptTokens(
                    systemPrompt, history, documents, context, userPrompt, resolvedModel
            );
            responseLengthDelta = currentTokens - afterLengthTokens;
            currentTokens = afterLengthTokens;
        }

        // Technique E: Hard Input Token Budget Trimming (never trims protected content)
        Integer maxInputTokens = cfg.maxInputTokens();
        if (maxInputTokens != null && maxInputTokens > 0 && currentTokens > maxInputTokens) {
            TokenBudgetTrimmer.BudgetTrimResult budgetResult = tokenBudgetTrimmer.trimToBudget(
                    systemPrompt,
                    history,
                    summaryMessageIndex,
                    documents,
                    context,
                    userPrompt,
                    resolvedModel,
                    maxInputTokens
            );
            history = budgetResult.history();
            documents = budgetResult.documents();
            context = budgetResult.context();
            optHistoryCount = history.size();
            selectedDocSections = documents.size();
            budgetTokensSaved = currentTokens - budgetResult.finalTokens();
            currentTokens = budgetResult.finalTokens();
            if (budgetResult.trimmed()) {
                notes.add("Trimmed " + budgetTokensSaved + " tokens to fit maxInputTokens budget of " + maxInputTokens + ".");
            }
        }

        int tokensSaved = originalTokens - currentTokens;
        double reductionPct = tokenCountingService.calculateReductionPercentage(originalTokens, currentTokens);
        boolean increaseDetected = currentTokens > originalTokens;
        if (increaseDetected) {
            notes.add("Warning: optimization increased estimated input tokens by "
                    + (currentTokens - originalTokens) + " tokens.");
        }

        OptimizationDetailsDto details = new OptimizationDetailsDto(
                true,
                historyApplied,
                docApplied,
                dupApplied,
                lengthApplied,
                origHistoryCount,
                optHistoryCount,
                origDocSections,
                selectedDocSections,
                duplicateParagraphsRemoved,
                effectiveMaxOutputTokens,
                notes
        );

        return new OptimizationResult(
                tokenizerName,
                systemPrompt,
                history,
                documents,
                context,
                userPrompt,
                effectiveMaxOutputTokens,
                originalTokens,
                currentTokens,
                tokensSaved,
                reductionPct,
                historyTokensSaved,
                documentTokensSaved,
                duplicateTokensSaved,
                responseLengthDelta,
                budgetTokensSaved,
                increaseDetected,
                details
        );
    }

    private int countDocumentSections(List<String> documents) {
        if (documents == null || documents.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (String doc : documents) {
            if (doc != null && !doc.isBlank()) {
                count += documentOptimizer.splitIntoSections(doc).size();
            }
        }
        return count;
    }
}
