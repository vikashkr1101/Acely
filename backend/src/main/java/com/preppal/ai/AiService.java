package com.preppal.ai;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The reliability layer: runs each AI operation through a provider failover chain
 * (order from preppal.ai.failover, e.g. Zhipu → Gemini → Groq → static fallback)
 * and records every attempt in ai_usage. Callers get a result no matter what —
 * the app never breaks on a rate limit.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiService {

    /** All LlmClient beans (Zhipu, Gemini, Groq); ordered at call time by config. */
    private final List<LlmClient> providers;
    private final AiUsageRepository usageRepo;

    /** Default failover order (generation, etc.) — overridable via AI_FAILOVER. */
    @Value("${preppal.ai.failover:ZHIPU,GEMINI,GROQ}")
    private List<String> failoverOrder;

    /** Scoring failover order — Gemini first (more consistent technical judging). */
    @Value("${preppal.ai.failover-score:GEMINI,ZHIPU,GROQ}")
    private List<String> scoreOrder;

    /** Times to retry the SAME provider (exponential backoff) on a 429 before failing over. 0 disables. */
    @Value("${preppal.ai.retry-429:2}")
    private int max429Retries;
    private static final long BACKOFF_BASE_MS = 500;

    /** Configured LLM providers, ordered by the per-operation failover config. */
    private List<LlmClient> clients(AiOperation op) {
        // Reading a resume is extraction, like scoring: it wants the consistent (and quicker) model first.
        List<String> order = (op == AiOperation.SCORE_ANSWER || op == AiOperation.PARSE_RESUME)
                ? scoreOrder : failoverOrder;
        List<LlmClient> ordered = new ArrayList<>();
        for (String name : order) {
            providers.stream()
                    .filter(c -> c.provider().name().equalsIgnoreCase(name.trim()) && c.isConfigured())
                    .findFirst()
                    .ifPresent(ordered::add);
        }
        return ordered;
    }

    public List<GeneratedQuestion> generateQuestions(UUID userId, UUID sessionId, String role, String jd, int count,
                                                     com.preppal.interview.InterviewType type,
                                                     com.preppal.interview.ExperienceLevel level,
                                                     com.preppal.interview.Difficulty difficulty, String contextHint,
                                                     String resumeBlock, Supplier<List<GeneratedQuestion>> readyMade) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, sessionId,
                c -> c.generateQuestions(role, jd, count, type, level, difficulty, contextHint, resumeBlock),
                readyMade);
    }

    /** A full mixed interview (spans sections; each question tagged). trackHint standardizes a checkpoint. */
    public List<GeneratedQuestion> generateMixed(UUID userId, UUID sessionId, String role, String jd, int count,
                                                 com.preppal.interview.ExperienceLevel level,
                                                 com.preppal.interview.Difficulty difficulty, String trackHint,
                                                 String resumeBlock, Supplier<List<GeneratedQuestion>> readyMade) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, sessionId,
                c -> c.generateMixed(role, jd, count, level, difficulty, trackHint, resumeBlock),
                readyMade);
    }

    public AnswerScore scoreAnswer(UUID userId, UUID sessionId, String question, String answer,
                                   com.preppal.interview.InterviewType type,
                                   com.preppal.interview.ExperienceLevel level, Rubric rubric,
                                   com.preppal.interview.Difficulty difficulty, Grounding grounding) {
        return withFailover(AiOperation.SCORE_ANSWER, userId, sessionId,
                c -> c.evaluateAnswer(question, answer, type, level, rubric, difficulty, grounding),
                AnswerScore::fallback);
    }

    /** Read a resume into its claims. If every provider is down the resume is still saved, unmapped. */
    public ResumeReading readResume(UUID userId, String resumeText) {
        return withFailover(AiOperation.PARSE_RESUME, userId, null,
                c -> c.readResume(resumeText),
                ResumeReading::unavailable);
    }

    /** Resume Defense questions for the numbered target claims; {@code offline} builds them without AI. */
    public List<GeneratedQuestion> generateDefense(UUID userId, String role,
                                                   com.preppal.interview.ExperienceLevel level,
                                                   String resumeBlock, String targets, int perClaim,
                                                   Supplier<List<GeneratedQuestion>> offline) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, null,
                c -> c.generateDefense(role, level, resumeBlock, targets, perClaim),
                offline);
    }

    /** One question per line of the plan, from the user's notes; {@code offline} builds them without AI. */
    public List<GeneratedQuestion> generateFromPassages(UUID userId, String title,
                                                        com.preppal.interview.ExperienceLevel level,
                                                        String material, boolean exam,
                                                        Supplier<List<GeneratedQuestion>> offline) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, null,
                c -> c.generateFromPassages(title, level, material, exam),
                offline);
    }

    /** One question per line of the plan, on a subject with no upload; {@code offline} builds them without AI. */
    public List<GeneratedQuestion> generateConcept(UUID userId, com.preppal.interview.ExperienceLevel level,
                                                   String request, boolean exam,
                                                   Supplier<List<GeneratedQuestion>> offline) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, null,
                c -> c.generateConcept(level, request, exam),
                offline);
    }

    /**
     * "Interview Tomorrow": the whole brief for one interview in ONE call. {@code readyMade} builds a
     * basic one without AI, and is passed only when the user was told the AI is busy and chose that.
     */
    public InterviewBrief planInterview(UUID userId, String role, String company, String jd,
                                        String resumeBlock, String history, Supplier<InterviewBrief> readyMade) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, null,
                c -> c.planInterview(role, company, jd, resumeBlock, history),
                readyMade);
    }

    /** One grounded follow-up question from the candidate's answer (empty string = none warranted). */
    public String followUp(UUID userId, UUID sessionId, String role,
                           com.preppal.interview.InterviewType type,
                           com.preppal.interview.ExperienceLevel level, String question, String answer) {
        return withFailover(AiOperation.GENERATE_QUESTIONS, userId, sessionId,
                c -> c.followUp(role, type, level, question, answer),
                () -> "");
    }

    public SessionAnalysis analyzeSession(UUID userId, UUID sessionId, String role,
                                          com.preppal.interview.InterviewType type,
                                          com.preppal.interview.ExperienceLevel level,
                                          String perQuestion, Integer overall) {
        return withFailover(AiOperation.ANALYZE_SESSION, userId, sessionId,
                c -> c.analyzeSession(role, type, level, perQuestion),
                () -> SessionAnalysis.fallback(overall));
    }

    // ── failover engine (shared by both operations) ─────────────────────────
    @FunctionalInterface
    private interface AiCall<T> {
        T run(LlmClient client) throws Exception;
    }

    private <T> T withFailover(AiOperation op, UUID userId, UUID sessionId, AiCall<T> call, Supplier<T> staticFallback) {
        boolean priorFailure = false;
        for (LlmClient client : clients(op)) {
            long t0 = System.currentTimeMillis();
            int attempt = 0;
            while (true) {
                try {
                    T result = withinDeadline(client, call);
                    record(client.provider(), op, userId, sessionId, true, priorFailure, t0, null);
                    return result;
                } catch (com.preppal.common.InvalidInputException e) {
                    throw e; // a user-input problem (e.g. gibberish role) — don't retry or fall back
                } catch (Exception e) {
                    // On a rate limit, briefly back off and retry the SAME provider before failing over —
                    // free-tier 429s are often transient bursts, and this avoids burning the next provider.
                    if (attempt < max429Retries && isRateLimited(e)) {
                        long wait = BACKOFF_BASE_MS << attempt; // 500ms, 1s, 2s, …
                        attempt++;
                        log.warn("AI provider {} rate-limited for {} — backing off {}ms (retry {}/{})",
                                client.provider(), op, wait, attempt, max429Retries);
                        try {
                            Thread.sleep(wait);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                        continue; // retry the same provider
                    }
                    log.warn("AI provider {} failed for {}: {}", client.provider(), op, e.getMessage());
                    record(client.provider(), op, userId, sessionId, false, priorFailure, t0, e.getMessage());
                    priorFailure = true;
                    break; // fail over to the next provider
                }
            }
        }
        // Writing the questions for a new round: ready-made ones are used only when the user has been
        // told the AI is busy and chose to carry on. Without that, stop here; nothing is created.
        if (staticFallback == null) throw new AiBusyException();
        long t0 = System.currentTimeMillis();
        T result = staticFallback.get();
        record(AiProvider.STATIC, op, userId, sessionId, true, true, t0, null);
        return result;
    }

    private static final java.util.concurrent.ExecutorService CALLS =
            java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();

    /**
     * Run one provider call under a TOTAL time limit. The HTTP client's own read timeout only limits
     * the silence between bytes, so a provider that trickles a response (seen on 2026-12-02: a "25 s"
     * call that ran 42 s) is never cut off by it. Here the call is abandoned at the provider's
     * deadline, whatever it is doing, and the failover chain moves on.
     */
    private static <T> T withinDeadline(LlmClient client, AiCall<T> call) throws Exception {
        java.util.concurrent.Future<T> running = CALLS.submit(() -> call.run(client));
        long seconds = client.deadline().toSeconds();
        try {
            return running.get(seconds, java.util.concurrent.TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            running.cancel(true);
            throw new IllegalStateException("No answer within " + seconds + " s");
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception cause) throw cause;   // keeps InvalidInputException etc. intact
            throw e;
        }
    }

    /** True if the failure is an HTTP 429 (rate limit) anywhere in the cause chain. */
    private static boolean isRateLimited(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            // Only a rate limit is retried on the same provider. A 503 ("model overloaded") is NOT: when
            // tried on 2026-12-02 the retries stalled for 25 s each, tripling the wait before failover.
            if (t instanceof org.springframework.web.client.RestClientResponseException rce
                    && rce.getStatusCode().value() == 429) {
                return true;
            }
            String m = t.getMessage();
            if (m != null && (m.contains("429") || m.toLowerCase().contains("too many requests"))) {
                return true;
            }
        }
        return false;
    }

    private void record(AiProvider provider, AiOperation op, UUID userId, UUID sessionId,
                        boolean success, boolean fellBack, long startedAt, String error) {
        // This is a log entry. If writing it fails (the database is briefly unreachable, the row is
        // rejected), the user's answer or round must still go through: a failed log line is never a
        // reason to show "Something went wrong".
        try {
            usageRepo.save(AiUsage.builder()
                    .provider(provider)
                    .operation(op)
                    .userId(userId)
                    .sessionId(sessionId)
                    .success(success)
                    .fellBack(fellBack)
                    .latencyMs((int) (System.currentTimeMillis() - startedAt))
                    .error(error == null ? null : error.substring(0, Math.min(error.length(), 500)))
                    .build());
        } catch (RuntimeException e) {
            log.warn("Couldn't record AI usage for {} {}: {}", provider, op, e.toString());
        }
    }
}
