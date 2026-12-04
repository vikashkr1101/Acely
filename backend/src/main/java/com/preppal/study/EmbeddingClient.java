package com.preppal.study;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.preppal.ai.AiOperation;
import com.preppal.ai.AiProvider;
import com.preppal.ai.AiUsage;
import com.preppal.ai.AiUsageRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Turns text into vectors (Gemini embeddings) for notes search.
 *
 * Unlike chat calls this has NO provider failover: vectors from different models live in different
 * spaces and can't be compared, so a second provider couldn't search what the first one indexed.
 * The fallback is instead the keyword half of the hybrid search — every method here returns null on
 * failure and callers carry on without vectors.
 */
@Component
@Slf4j
public class EmbeddingClient {

    /** Stored vector size. Must match the vector(768) column in V19. */
    public static final int DIMENSIONS = 768;
    /** Gemini's batch endpoint takes up to 100 texts per request. */
    private static final int BATCH = 100;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final AiUsageRepository usage;
    private final RestClient http = com.preppal.ai.AiHttp.client(com.preppal.ai.AiHttp.FASTEST);

    public EmbeddingClient(@Value("${preppal.gemini.api-key:}") String apiKey,
                           @Value("${preppal.gemini.embedding-model:gemini-embedding-001}") String model,
                           @Value("${preppal.gemini.base-url}") String baseUrl,
                           AiUsageRepository usage) {
        this.apiKey = apiKey;
        this.model = model;
        this.baseUrl = baseUrl;
        this.usage = usage;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Embed passages for storage. Returns one vector per text, or null if embedding is unavailable. */
    public List<float[]> embedDocuments(UUID userId, List<String> texts) {
        return embed(userId, texts, "RETRIEVAL_DOCUMENT");
    }

    /** Embed a search query. Returns null if embedding is unavailable. */
    public float[] embedQuery(UUID userId, String query) {
        List<float[]> out = embed(userId, List.of(query), "RETRIEVAL_QUERY");
        return out == null ? null : out.get(0);
    }

    private List<float[]> embed(UUID userId, List<String> texts, String taskType) {
        if (!isConfigured() || texts.isEmpty()) return null;
        long t0 = System.currentTimeMillis();
        try {
            List<float[]> all = new ArrayList<>(texts.size());
            for (int from = 0; from < texts.size(); from += BATCH) {
                all.addAll(batch(texts.subList(from, Math.min(texts.size(), from + BATCH)), taskType));
            }
            record(userId, true, t0, null);
            return all;
        } catch (Exception e) {
            log.warn("Embedding failed ({} texts) — falling back to keyword search: {}", texts.size(), e.getMessage());
            record(userId, false, t0, e.getMessage());
            return null;
        }
    }

    private List<float[]> batch(List<String> texts, String taskType) throws Exception {
        List<Map<String, Object>> requests = new ArrayList<>();
        for (String text : texts) {
            requests.add(Map.of(
                    "model", "models/" + model,
                    "content", Map.of("parts", List.of(Map.of("text", text))),
                    "taskType", taskType,
                    "outputDimensionality", DIMENSIONS));
        }
        String raw = http.post()
                .uri(baseUrl + "/models/" + model + ":batchEmbedContents?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("requests", requests))
                .retrieve()
                .body(String.class);

        JsonNode embeddings = MAPPER.readTree(raw).path("embeddings");
        if (!embeddings.isArray() || embeddings.size() != texts.size()) {
            throw new IllegalStateException("Expected " + texts.size() + " embeddings, got " + embeddings.size());
        }
        List<float[]> out = new ArrayList<>();
        for (JsonNode e : embeddings) {
            JsonNode values = e.path("values");
            if (values.size() != DIMENSIONS) {
                throw new IllegalStateException("Expected " + DIMENSIONS + " dimensions, got " + values.size());
            }
            float[] v = new float[DIMENSIONS];
            for (int i = 0; i < DIMENSIONS; i++) v[i] = (float) values.get(i).asDouble();
            out.add(normalize(v));
        }
        return out;
    }

    /** Unit length. A vector truncated below the model's native size is not normalised by the API. */
    static float[] normalize(float[] v) {
        double sum = 0;
        for (float x : v) sum += (double) x * x;
        double norm = Math.sqrt(sum);
        if (norm == 0) return v;
        for (int i = 0; i < v.length; i++) v[i] = (float) (v[i] / norm);
        return v;
    }

    private void record(UUID userId, boolean success, long startedAt, String error) {
        try {
            usage.save(AiUsage.builder()
                    .provider(AiProvider.GEMINI)
                    .operation(AiOperation.EMBED)
                    .userId(userId)
                    .success(success)
                    .fellBack(false)
                    .latencyMs((int) (System.currentTimeMillis() - startedAt))
                    .error(error == null ? null : error.substring(0, Math.min(error.length(), 500)))
                    .build());
        } catch (Exception ignored) { /* usage logging must never break an upload */ }
    }
}
