package com.smartllmgateway.evaluation;

import java.util.List;

/**
 * Precision, recall, and false-hit breakdown at a single similarity threshold.
 */
public record SemanticCacheThresholdResult(
        double threshold,
        int totalPairs,
        int truePositives,
        int falsePositives,
        int falseNegatives,
        int trueNegatives,
        double precision,
        double recall,
        List<String> falseHitExamples,
        List<String> missedHitExamples
) {
}
