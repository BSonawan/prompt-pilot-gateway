-- Enable pgvector extension for semantic similarity search in PostgreSQL
CREATE EXTENSION IF NOT EXISTS vector;

-- Semantic cache storage table with metadata isolation columns and pgvector embedding
CREATE TABLE IF NOT EXISTS semantic_cache_entries (
    id BIGSERIAL PRIMARY KEY,
    user_key VARCHAR(128) NOT NULL,
    model VARCHAR(128) NOT NULL,
    system_prompt_hash VARCHAR(64) NOT NULL,
    chat_history_hash VARCHAR(64) NOT NULL,
    context_hash VARCHAR(64) NOT NULL,
    generation_params_hash VARCHAR(64) NOT NULL,
    question_text TEXT NOT NULL,
    response_text TEXT NOT NULL,
    embedding_json TEXT NOT NULL,
    embedding vector(384),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_semantic_cache_isolation
    ON semantic_cache_entries (user_key, model, system_prompt_hash, chat_history_hash, context_hash, generation_params_hash);

CREATE INDEX IF NOT EXISTS idx_semantic_cache_embedding_hnsw
    ON semantic_cache_entries USING hnsw (embedding vector_cosine_ops);
