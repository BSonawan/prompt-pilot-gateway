package com.smartllmgateway.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Details of which token optimization techniques executed and how the prompt changed")
public record OptimizationDetailsDto(
        boolean optimizationEnabled,
        boolean chatHistoryOptimized,
        boolean documentOptimized,
        boolean duplicatesRemoved,
        boolean responseLengthControlled,
        int originalHistoryCount,
        int optimizedHistoryCount,
        int originalDocumentSections,
        int selectedDocumentSections,
        int duplicateParagraphsRemoved,
        Integer configuredMaxOutputTokens,
        List<String> notes
) {
}
