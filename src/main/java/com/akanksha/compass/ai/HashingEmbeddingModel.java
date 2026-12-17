package com.akanksha.compass.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * A deterministic embedding model that needs no key and no download.
 *
 * Every word is hashed into one of {@link #DIMENSIONS} buckets, and the bucket
 * gets a count. The vector is then normalised, so cosine similarity between two
 * vectors is a measure of shared vocabulary.
 *
 * This is the "hashing trick" from text classification. It is not as good as a
 * trained embedding model: it knows nothing about synonyms or word order. It is
 * good enough to demo retrieval, it is completely reproducible, and it costs
 * nothing. Swapping in a real model means providing a different
 * {@link EmbeddingModel} bean; nothing else in the application changes.
 */
public class HashingEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 256;

    private static final List<String> STOPWORDS = List.of(
            "the", "a", "an", "and", "or", "of", "to", "in", "on", "for", "is", "are", "was", "were",
            "be", "with", "as", "at", "by", "from", "it", "this", "that", "we", "you", "i", "our");

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> embeddings = new ArrayList<>();
        List<String> inputs = request.getInstructions();
        for (int index = 0; index < inputs.size(); index++) {
            embeddings.add(new Embedding(embedText(inputs.get(index)), index));
        }
        return new EmbeddingResponse(embeddings);
    }

    @Override
    public float[] embed(Document document) {
        return embedText(document.getText());
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    public float[] embedText(String text) {
        float[] vector = new float[DIMENSIONS];
        if (text == null || text.isBlank()) {
            return vector;
        }
        for (String word : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (word.length() < 2 || STOPWORDS.contains(word)) {
                continue;
            }
            int bucket = Math.floorMod(word.hashCode(), DIMENSIONS);
            vector[bucket] += 1.0f;
        }
        double norm = 0.0;
        for (float value : vector) {
            norm += value * value;
        }
        if (norm > 0) {
            float length = (float) Math.sqrt(norm);
            for (int index = 0; index < vector.length; index++) {
                vector[index] /= length;
            }
        }
        return vector;
    }
}
