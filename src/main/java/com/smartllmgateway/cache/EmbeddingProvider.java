package com.smartllmgateway.cache;

/**
 * Generates normalized dense vector embeddings for semantic similarity search.
 */
public interface EmbeddingProvider {

    /**
     * Converts input text into an L2-normalized embedding vector.
     */
    float[] embed(String text);

    /**
     * Returns the fixed embedding vector dimensionality.
     */
    int getDimensions();

    /**
     * Human-readable identifier of the embedding strategy.
     */
    String getProviderName();
}
