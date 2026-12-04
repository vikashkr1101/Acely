package com.preppal.ai;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * The HTTP client every AI provider call goes through. Its one job is to carry time limits: a free-tier
 * provider sometimes accepts a request and then never answers, and without a limit that call never
 * fails, so the failover chain never gets the chance to try the next provider.
 */
public final class AiHttp {

    private AiHttp() {
    }

    private static final Duration CONNECT = Duration.ofSeconds(5);
    // How long to wait for one answer, per provider — sized to how each normally behaves, so a stall is
    // caught quickly on a fast provider without cutting off a slow one that is still working.
    // Measured 2026-12-02: Gemini 1-8 s when healthy; Zhipu 10-90 s. Together (25 + 20 + 80 = 125 s)
    // they stay inside the browser's 180 s limit for AI requests.
    public static final Duration FAST = Duration.ofSeconds(25);     // Gemini
    public static final Duration FASTEST = Duration.ofSeconds(20);  // Groq, embeddings
    public static final Duration SLOW = Duration.ofSeconds(80);     // Zhipu

    public static RestClient client(Duration read) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT);
        factory.setReadTimeout(read);
        return RestClient.builder().requestFactory(factory).build();
    }
}
