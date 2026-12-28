package com.smartllmgateway.statistics;

import com.smartllmgateway.config.ModelPricingProperties;
import com.smartllmgateway.config.ModelPricingProperties.ModelPrice;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Calculates USD token costs solely from explicitly configured model pricing.
 * Returns null if no pricing is configured for a model (never fabricates rates).
 */
@Component
public class PricingCalculator {

    private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");

    private final ModelPricingProperties pricingProperties;

    public PricingCalculator(ModelPricingProperties pricingProperties) {
        this.pricingProperties = pricingProperties;
    }

    public boolean isPricingConfigured(String model) {
        return findPrice(model) != null;
    }

    public BigDecimal calculateCostUsd(String model, int inputTokens, int outputTokens) {
        ModelPrice price = findPrice(model);
        if (price == null) {
            return null;
        }
        BigDecimal inputCost = BigDecimal.valueOf(Math.max(0, inputTokens))
                .multiply(price.getInputCostPerMillionUsd())
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);
        BigDecimal outputCost = BigDecimal.valueOf(Math.max(0, outputTokens))
                .multiply(price.getOutputCostPerMillionUsd())
                .divide(ONE_MILLION, 8, RoundingMode.HALF_UP);
        return inputCost.add(outputCost).setScale(8, RoundingMode.HALF_UP);
    }

    private ModelPrice findPrice(String model) {
        if (model == null || model.isBlank() || pricingProperties.getModels() == null) {
            return null;
        }
        String trimmed = model.trim();
        for (Map.Entry<String, ModelPrice> entry : pricingProperties.getModels().entrySet()) {
            if (entry.getKey().equalsIgnoreCase(trimmed)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
