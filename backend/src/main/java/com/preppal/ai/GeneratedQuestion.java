package com.preppal.ai;

import com.preppal.interview.InterviewType;

/**
 * A generated question. {@code type} is the section it belongs to — set for MIXED sessions
 * (Mock Interview / Checkpoint) so each question is scored on its own rubric; null for a
 * single-type session (the session's type applies).
 *
 * {@code ref} is the 1-based number of the thing the question is grounded in, as it was numbered in
 * the prompt: a resume claim, or a passage of the user's notes. Null when it targets nothing specific.
 */
public record GeneratedQuestion(String text, InterviewType type, Integer ref) {

    public GeneratedQuestion(String text) {
        this(text, null, null);
    }

    public GeneratedQuestion(String text, InterviewType type) {
        this(text, type, null);
    }
}
