package com.smartllmgateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * Holds configured per-million-token pricing for known LLM models.
 * If a model is not present in this map, API cost is reported as unconfigured rather than fabricated.
 */
@ConfigurationProperties(prefix = "gateway.pricing")
public class ModelPricingProperties {

    private Map<String, ModelPrice> models = new HashMap<>();

    public Map<String, ModelPrice> getModels() {
        return models;
    }

    public void setModels(Map<String, ModelPrice> models) {
        this.models = models;
    }

    public static class ModelPrice {
        private BigDecimal inputCostPerMillionUsd = BigDecimal.ZERO;
        private BigDecimal outputCostPerMillionUsd = BigDecimal.ZERO;

        public BigDecimal getInputCostPerMillionUsd() {
            return inputCostPerMillionUsd;
        }

        public void setInputCostPerMillionUsd(BigDecimal inputCostPerMillionUsd) {
            this.inputCostPerMillionUsd = inputCostPerMillionUsd;
        }

        public BigDecimal getOutputCostPerMillionUsd() {
            return outputCostPerMillionUsd;
        }

        public void setOutputCostPerMillionUsd(BigDecimal outputCostPerMillionUsd) {
            this.outputCostPerMillionUsd = outputCostPerMillionUsd;
        }
    }
}
