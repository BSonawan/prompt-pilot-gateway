package com.smartllmgateway.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartllmgateway.cache.CacheIsolationKeyBuilder.IsolationFingerprint;
import com.smartllmgateway.cache.VectorMath;
import com.smartllmgateway.config.GatewayProperties;
import com.smartllmgateway.entity.SemanticCacheEntry;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Dual-mode semantic cache persistence & similarity search store:
 * - On PostgreSQL with pgvector extension installed: uses native vector(N) column and
 *   cosine distance operator (<=>) with HNSW indexing.
 * - On H2 (unit/integration tests without Docker) or PostgreSQL without pgvector compiled:
 *   uses JPA isolation filtering + exact Java cosine similarity so behavior remains identical.
 */
@Component
public class PgVectorSemanticCacheStore {

    private static final Logger log = LoggerFactory.getLogger(PgVectorSemanticCacheStore.class);

    private final SemanticCacheRepository jpaRepository;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final GatewayProperties properties;

    private final AtomicBoolean postgresDetected = new AtomicBoolean(false);
    private final AtomicBoolean pgvectorEnabled = new AtomicBoolean(false);

    public PgVectorSemanticCacheStore(
            SemanticCacheRepository jpaRepository,
            JdbcTemplate jdbcTemplate,
            DataSource dataSource,
            ObjectMapper objectMapper,
            GatewayProperties properties) {
        this.jpaRepository = jpaRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @PostConstruct
    public void initializeVectorSupport() {
        try (Connection conn = dataSource.getConnection()) {
            String productName = conn.getMetaData().getDatabaseProductName();
            boolean isPostgres = productName != null && productName.toLowerCase().contains("postgresql");
            postgresDetected.set(isPostgres);
            if (!isPostgres) {
                log.info("Database detected as {}. Semantic cache will use JPA + Java cosine similarity.", productName);
                return;
            }

            Boolean vectorAvailable = jdbcTemplate.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM pg_available_extensions WHERE name = 'vector')",
                    Boolean.class
            );
            if (!Boolean.TRUE.equals(vectorAvailable)) {
                log.warn("PostgreSQL detected, but pgvector extension is NOT installed. "
                        + "Falling back to JPA + Java cosine similarity.");
                pgvectorEnabled.set(false);
                return;
            }

            int dim = Math.max(64, properties.getCache().getEmbeddingDimensions());
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS vector");
            jdbcTemplate.execute("ALTER TABLE semantic_cache_entries ADD COLUMN IF NOT EXISTS generation_params_hash VARCHAR(64) NOT NULL DEFAULT ''");
            jdbcTemplate.execute("ALTER TABLE semantic_cache_entries ADD COLUMN IF NOT EXISTS embedding vector(" + dim + ")");
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_semantic_cache_embedding_hnsw "
                    + "ON semantic_cache_entries USING hnsw (embedding vector_cosine_ops)");
            pgvectorEnabled.set(true);
            log.info("PostgreSQL pgvector extension enabled with vector({}) cosine similarity index.", dim);
        } catch (Exception ex) {
            pgvectorEnabled.set(false);
            log.warn("Could not initialize pgvector extension ({}). Using JPA + Java cosine similarity.", ex.getMessage());
        }
    }

    public boolean isPostgresDetected() {
        return postgresDetected.get();
    }

    public boolean isPgvectorEnabled() {
        return pgvectorEnabled.get();
    }

    public void save(IsolationFingerprint fingerprint, String questionText, String responseText, float[] embedding) {
        SemanticCacheEntry entry = new SemanticCacheEntry();
        entry.setUserKey(fingerprint.userKey());
        entry.setModel(fingerprint.model());
        entry.setSystemPromptHash(fingerprint.systemPromptHash());
        entry.setChatHistoryHash(fingerprint.chatHistoryHash());
        entry.setContextHash(fingerprint.contextHash());
        entry.setGenerationParamsHash(fingerprint.generationParamsHash());
        entry.setQuestionText(questionText);
        entry.setResponseText(responseText);
        entry.setEmbeddingJson(serializeEmbedding(embedding));
        entry.setCreatedAt(Instant.now());

        SemanticCacheEntry saved = jpaRepository.save(entry);

        if (pgvectorEnabled.get()) {
            String literal = VectorMath.toPgVectorLiteral(embedding);
            jdbcTemplate.update(
                    "UPDATE semantic_cache_entries SET embedding = CAST(? AS vector) WHERE id = ?",
                    literal,
                    saved.getId()
            );
        }
    }

    public Optional<SemanticMatch> findBestMatch(
            IsolationFingerprint fingerprint,
            float[] queryEmbedding,
            double similarityThreshold,
            long ttlSeconds) {

        Instant cutoff = Instant.now().minusSeconds(Math.max(1L, ttlSeconds));

        if (pgvectorEnabled.get()) {
            return findViaPgVector(fingerprint, queryEmbedding, similarityThreshold, cutoff);
        }
        return findViaJpaAndCosine(fingerprint, queryEmbedding, similarityThreshold, cutoff);
    }

    private Optional<SemanticMatch> findViaPgVector(
            IsolationFingerprint fingerprint,
            float[] queryEmbedding,
            double similarityThreshold,
            Instant cutoff) {
        String vectorLiteral = VectorMath.toPgVectorLiteral(queryEmbedding);
        String sql = """
                SELECT response_text, question_text, (1.0 - (embedding <=> CAST(? AS vector))) AS similarity
                FROM semantic_cache_entries
                WHERE user_key = ?
                  AND model = ?
                  AND system_prompt_hash = ?
                  AND chat_history_hash = ?
                  AND context_hash = ?
                  AND generation_params_hash = ?
                  AND created_at >= ?
                  AND embedding IS NOT NULL
                  AND (1.0 - (embedding <=> CAST(? AS vector))) >= ?
                ORDER BY embedding <=> CAST(? AS vector) ASC
                LIMIT 1
                """;
        List<SemanticMatch> matches = jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new SemanticMatch(
                        rs.getString("response_text"),
                        rs.getString("question_text"),
                        rs.getDouble("similarity")
                ),
                vectorLiteral,
                fingerprint.userKey(),
                fingerprint.model(),
                fingerprint.systemPromptHash(),
                fingerprint.chatHistoryHash(),
                fingerprint.contextHash(),
                fingerprint.generationParamsHash(),
                java.sql.Timestamp.from(cutoff),
                vectorLiteral,
                similarityThreshold,
                vectorLiteral
        );
        return matches.isEmpty() ? Optional.empty() : Optional.of(matches.get(0));
    }

    private Optional<SemanticMatch> findViaJpaAndCosine(
            IsolationFingerprint fingerprint,
            float[] queryEmbedding,
            double similarityThreshold,
            Instant cutoff) {
        List<SemanticCacheEntry> candidates =
                jpaRepository.findByUserKeyAndModelAndSystemPromptHashAndChatHistoryHashAndContextHashAndGenerationParamsHashAndCreatedAtAfter(
                        fingerprint.userKey(),
                        fingerprint.model(),
                        fingerprint.systemPromptHash(),
                        fingerprint.chatHistoryHash(),
                        fingerprint.contextHash(),
                        fingerprint.generationParamsHash(),
                        cutoff
                );

        SemanticMatch best = null;
        for (SemanticCacheEntry candidate : candidates) {
            float[] candidateVec = deserializeEmbedding(candidate.getEmbeddingJson());
            double similarity = VectorMath.cosineSimilarity(queryEmbedding, candidateVec);
            if (similarity >= similarityThreshold && (best == null || similarity > best.similarity())) {
                best = new SemanticMatch(candidate.getResponseText(), candidate.getQuestionText(), similarity);
            }
        }
        return Optional.ofNullable(best);
    }

    public long countEntries() {
        return jpaRepository.count();
    }

    public void clearAll() {
        jpaRepository.deleteAll();
    }

    private String serializeEmbedding(float[] embedding) {
        try {
            return objectMapper.writeValueAsString(embedding);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize embedding vector", ex);
        }
    }

    private float[] deserializeEmbedding(String json) {
        try {
            return objectMapper.readValue(json, float[].class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize embedding vector", ex);
        }
    }

    public record SemanticMatch(String responseText, String matchedQuestion, double similarity) {
    }
}
