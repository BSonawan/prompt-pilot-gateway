package com.smartllmgateway.optimizer;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.dto.ChatRequest;
import com.smartllmgateway.dto.OptimizerConfigDto;
import com.smartllmgateway.dto.OptimizerOverridesDto;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe runtime configuration manager for the Token Optimizer.
 * Allows global updates via POST /api/v1/optimizer/config and per-request overrides.
 */
@Component
public class OptimizerConfigManager {

    private final AtomicReference<OptimizerConfigDto> currentConfig;

    public OptimizerConfigManager(GatewayProperties properties) {
        GatewayProperties.OptimizerProperties opt = properties.getOptimizer();
        this.currentConfig = new AtomicReference<>(new OptimizerConfigDto(
                opt.isOptimizationEnabled(),
                opt.isChatHistoryOptimizationEnabled(),
                opt.isDocumentOptimizationEnabled(),
                opt.isDuplicateRemovalEnabled(),
                opt.isResponseLengthControlEnabled(),
                opt.getKeepRecentMessages(),
                opt.getMaxDocumentSections(),
                opt.getMinDocumentSectionScore(),
                opt.getDefaultMaxOutputTokens(),
                opt.getMaxInputTokens(),
                opt.isAppendConcisePromptInstruction()
        ));
    }

    public OptimizerConfigDto getConfig() {
        return currentConfig.get();
    }

    public OptimizerConfigDto updateConfig(OptimizerConfigDto updated) {
        OptimizerConfigDto normalized = new OptimizerConfigDto(
                updated.optimizationEnabled(),
                updated.chatHistoryOptimizationEnabled(),
                updated.documentOptimizationEnabled(),
                updated.duplicateRemovalEnabled(),
                updated.responseLengthControlEnabled(),
                updated.keepRecentMessages(),
                updated.maxDocumentSections(),
                updated.minDocumentSectionScore(),
                updated.defaultMaxOutputTokens(),
                updated.maxInputTokens() != null ? updated.maxInputTokens() : currentConfig.get().maxInputTokens(),
                updated.appendConcisePromptInstruction()
        );
        currentConfig.set(normalized);
        return normalized;
    }

    public OptimizerConfigDto resolveEffectiveConfig(ChatRequest request) {
        OptimizerConfigDto base = currentConfig.get();
        OptimizerOverridesDto ov = request != null ? request.optimizerConfig() : null;
        Integer reqMaxTokens = request != null ? request.maxOutputTokens() : null;

        if (ov == null && reqMaxTokens == null) {
            return base;
        }

        return new OptimizerConfigDto(
                ov != null && ov.optimizationEnabled() != null ? ov.optimizationEnabled() : base.optimizationEnabled(),
                ov != null && ov.chatHistoryOptimizationEnabled() != null ? ov.chatHistoryOptimizationEnabled() : base.chatHistoryOptimizationEnabled(),
                ov != null && ov.documentOptimizationEnabled() != null ? ov.documentOptimizationEnabled() : base.documentOptimizationEnabled(),
                ov != null && ov.duplicateRemovalEnabled() != null ? ov.duplicateRemovalEnabled() : base.duplicateRemovalEnabled(),
                ov != null && ov.responseLengthControlEnabled() != null ? ov.responseLengthControlEnabled() : base.responseLengthControlEnabled(),
                ov != null && ov.keepRecentMessages() != null ? Math.max(0, ov.keepRecentMessages()) : base.keepRecentMessages(),
                ov != null && ov.maxDocumentSections() != null ? Math.max(1, ov.maxDocumentSections()) : base.maxDocumentSections(),
                base.minDocumentSectionScore(),
                ov != null && ov.maxOutputTokens() != null
                        ? ov.maxOutputTokens()
                        : (reqMaxTokens != null ? reqMaxTokens : base.defaultMaxOutputTokens()),
                ov != null && ov.maxInputTokens() != null
                        ? ov.maxInputTokens()
                        : base.maxInputTokens(),
                ov != null && ov.appendConcisePromptInstruction() != null
                        ? ov.appendConcisePromptInstruction()
                        : base.appendConcisePromptInstruction()
        );
    }
}
