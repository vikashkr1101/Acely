package com.preppal.ai;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/** Free primary provider: Zhipu GLM (OpenAI-compatible chat completions). */
@Component
public class ZhipuClient extends LlmClient {

    private final String apiKey;
    private final String model;
    private final String baseUrl;
    private final RestClient http = AiHttp.client(AiHttp.SLOW);

    public ZhipuClient(
            @Value("${preppal.zhipu.api-key:}") String apiKey,
            @Value("${preppal.zhipu.model}") String model,
            @Value("${preppal.zhipu.base-url}") String baseUrl) {
        this.apiKey = apiKey;
        this.model = model;
        this.baseUrl = baseUrl;
    }

    /** Zhipu's free tier is slow but usually does answer — measured 10-90 s on 2026-12-02. */
    @Override
    public java.time.Duration deadline() {
        return java.time.Duration.ofSeconds(80);
    }

    @Override
    public AiProvider provider() {
        return AiProvider.ZHIPU;
    }

    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    protected String complete(String systemPrompt, String userPrompt, double temperature) throws Exception {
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
