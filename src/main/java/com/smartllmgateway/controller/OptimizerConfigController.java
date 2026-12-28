package com.smartllmgateway.controller;

import com.smartllmgateway.dto.OptimizerConfigDto;
import com.smartllmgateway.optimizer.OptimizerConfigManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Allows enabling, disabling, and tuning each token optimization technique dynamically at runtime.
 */
@RestController
@RequestMapping("/api/v1/optimizer")
@Tag(name = "Token Optimizer Config", description = "Configure independent token optimization techniques at runtime")
public class OptimizerConfigController {

    private final OptimizerConfigManager configManager;

    public OptimizerConfigController(OptimizerConfigManager configManager) {
        this.configManager = configManager;
    }

    @GetMapping("/config")
    @Operation(summary = "Get active token optimizer configuration")
    public OptimizerConfigDto getConfig() {
        return configManager.getConfig();
    }

    @PostMapping("/config")
    @Operation(summary = "Update token optimizer technique toggles and thresholds at runtime")
    public OptimizerConfigDto updateConfig(@Valid @RequestBody OptimizerConfigDto updatedConfig) {
        return configManager.updateConfig(updatedConfig);
    }
}
