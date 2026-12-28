package com.smartllmgateway.repository;

import com.smartllmgateway.entity.SemanticCacheEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface SemanticCacheRepository extends JpaRepository<SemanticCacheEntry, Long> {

    List<SemanticCacheEntry> findByUserKeyAndModelAndSystemPromptHashAndChatHistoryHashAndContextHashAndGenerationParamsHashAndCreatedAtAfter(
            String userKey,
            String model,
            String systemPromptHash,
            String chatHistoryHash,
            String contextHash,
            String generationParamsHash,
            Instant cutoffTime
    );
}
