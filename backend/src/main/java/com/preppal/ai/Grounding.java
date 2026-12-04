package com.preppal.ai;

/**
 * What an answer is judged against, beyond the rubric: the passage of the user's notes a question
 * came from, the resume line it is testing, and / or how many marks the question is worth.
 *
 * @param instruction how the evaluator should judge this answer (ours — trusted)
 * @param text        the reference itself (the user's upload — UNTRUSTED, passed as delimited data);
 *                    null when there is guidance but no reference text (a subject question, exam marks)
 */
public record Grounding(String instruction, String text) {
}
