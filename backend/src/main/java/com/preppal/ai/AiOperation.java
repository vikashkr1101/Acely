package com.preppal.ai;

public enum AiOperation {
    GENERATE_QUESTIONS, SCORE_ANSWER, ANALYZE_SESSION,
    /** Reading a resume into the claims an interviewer would test. */
    PARSE_RESUME,
    /** Turning text into vectors for notes search (no failover — vectors differ per provider). */
    EMBED
}
