package com.smartllmgateway.provider;

import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.optimizer.TokenCountingService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Registry and router selecting Primary and Backup LLMProvider implementations.
 * Keeps provider lookup decoupled from core gateway business logic.
 */
@Component
public class LLMProviderRouter {

    private final GatewayProperties properties;
    private final Map<String, LLMProvider> providersByKey = new LinkedHashMap<>();
    private final FakeLLMProvider fakePrimaryProvider;
    private final FakeLLMProvider fakeBackupProvider;

    public LLMProviderRouter(
            GatewayProperties properties,
            TokenCountingService tokenCountingService,
            List<LLMProvider> springProviders) {
        this.properties = properties;
        this.fakePrimaryProvider = new FakeLLMProvider(
                "fake-primary",
                properties.getProviders().getPrimary().getModel(),
                tokenCountingService
        );
        this.fakeBackupProvider = new FakeLLMProvider(
                "fake-backup",
                properties.getProviders().getBackup().getModel(),
                tokenCountingService
        );

        providersByKey.put("fake", fakePrimaryProvider);
        providersByKey.put("fake-primary", fakePrimaryProvider);
        providersByKey.put("fake-backup", fakeBackupProvider);

        for (LLMProvider provider : springProviders) {
            providersByKey.put(provider.getProviderName(), provider);
            if ("openai-compatible".equals(provider.getProviderName())) {
                providersByKey.put("openai", provider);
            }
        }
    }

    public LLMProvider getPrimaryProvider() {
        String configuredType = properties.getProviders().getPrimary().getType();
        return providersByKey.getOrDefault(configuredType, fakePrimaryProvider);
    }

    public LLMProvider getBackupProvider() {
        String configuredType = properties.getProviders().getBackup().getType();
        return providersByKey.getOrDefault(configuredType, fakeBackupProvider);
    }

    public FakeLLMProvider getFakePrimaryProvider() {
        return fakePrimaryProvider;
    }

    public FakeLLMProvider getFakeBackupProvider() {
        return fakeBackupProvider;
    }

    public String resolveEffectiveModel(String requestedModel) {
        if (requestedModel != null && !requestedModel.isBlank()) {
            return requestedModel.trim();
        }
        return getPrimaryProvider().getDefaultModel();
    }
}
