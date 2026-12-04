package com.preppal.interview;

/**
 * The kind of question, and therefore which rubric scores it.
 * HR / TECHNICAL / BEHAVIORAL / PROJECT are the interview sections. KNOWLEDGE is a question asked
 * from the user's own uploaded notes (Study) — scored against that material, and kept out of the
 * interview-section analytics (dashboard by-type, journey).
 */
public enum InterviewType {
    HR, TECHNICAL, BEHAVIORAL, PROJECT, KNOWLEDGE;

    /** True for the four real interview sections (everything except notes questions). */
    public boolean isInterviewSection() {
        return this != KNOWLEDGE;
    }
}
