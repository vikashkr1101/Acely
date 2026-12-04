package com.preppal.ai;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Groq (OpenAI-compatible chat completions, very fast).
 *
 * <p>Groq's free plan limits each MODEL separately (8,000 tokens a minute each, measured 2026-12-03),
 * so when the main model says "rate limit" the same call is tried on the fallback models before this
 * provider gives up. That multiplies the free allowance without another account.
 */
@Slf4j
@Component
public class GroqClient extends LlmClient {

    private final String apiKey;
    /** The main model first, then the fallbacks, in the order they are tried. */
    private final List<String> models;
    private final String baseUrl;
    private final RestClient http = AiHttp.client(AiHttp.FASTEST);

    public GroqClient(
            @Value("${preppal.groq.api-key:}") String apiKey,
            @Value("${preppal.groq.model}") String model,
            @Value("${preppal.groq.fallback-models:}") String fallbackModels,
            @Value("${preppal.groq.base-url}") String baseUrl) {
        this.apiKey = apiKey;
        List<String> all = new ArrayList<>();
        all.add(model.trim());
        Arrays.stream(fallbackModels.split(","))
                .map(String::trim)
                .filter(m -> !m.isEmpty() && !all.contains(m))
                .forEach(all::add);
        this.models = List.copyOf(all);
        this.baseUrl = baseUrl;
    }

    @Override
    public AiProvider provider() {
        return AiProvider.GROQ;
    }

    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    protected String complete(String systemPrompt, String userPrompt, double temperature) throws Exception {
        RestClientResponseException last = null;
        for (String model : models) {
            try {
                return completeWith(model, systemPrompt, userPrompt, temperature);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                // 429 = this model's allowance is used up for now; 404 = the model was retired.
                // Either way another model may still answer. Anything else is a real failure.
                // 400 "json_validate_failed" = this model could not finish the JSON asked for (seen on the
                // smaller model with a long answer); a different model often can.
                boolean brokenJson = status == 400 && e.getResponseBodyAsString().contains("json_validate_failed");
                if (status != 429 && status != 404 && !brokenJson) throw e;
                last = e;
                log.warn("Groq model {} unavailable ({}), trying the next Groq model", model, status);
            }
        }
        throw last;
    }

    private String completeWith(String model, String systemPrompt, String userPrompt, double temperature) throws Exception {
        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", temperature,
                "response_format", Map.of("type", "json_object"),
                "messages", List.of(
                        Map.of("role", "system", "content", styled(systemPrompt)),
                        Map.of("role", "user", "content", userPrompt)));

        String raw = http.post()
                .uri(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(String.class);

        JsonNode resp = MAPPER.readTree(raw);
        return resp.path("choices").path(0).path("message").path("content").asText();
    }
}
