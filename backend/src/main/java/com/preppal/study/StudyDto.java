package com.preppal.study;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Shapes for the Study tab. */
public final class StudyDto {

    private StudyDto() {
    }

    /** One set of notes in the list. covered = sections asked at least once; solid = sections last scored ≥70. */
    public record Summary(UUID id, String title, Instant createdAt, int sections, int covered, int solid) {
    }

    /**
     * One passage of the notes, as a tile on the mastery map.
     * status: UNTESTED · SOLID (≥70) · SHAKY (40–69) · WEAK (&lt;40) — from the latest scored answer on it.
     */
    public record Section(UUID id, int ordinal, String label, String preview, String status, Integer score) {
    }

    public record Detail(UUID id, String title, Instant createdAt, int sections, int covered, int solid,
                         boolean semanticSearch,      // false = topic search is keyword-only for these notes
                         int suggestedCount,
                         List<Section> map) {
    }

    /**
     * How a round should be asked — shared by notes and subject sessions.
     *
     * topic: the portion to be asked about (blank = a mix).
     * style: INTERVIEW (default — spoken-style questions, {@code count} of them) or EXAM (questions that
     * carry marks: {@code twoMark} + {@code fiveMark} + {@code tenMark} of them, {@code count} ignored).
     */
    public record StartRequest(String topic, Integer count, String style,
                               Integer twoMark, Integer fiveMark, Integer tenMark,
                               java.util.UUID sectionId,     // notes only: ask from exactly this section
                               Boolean allowStandard,        // told the AI is busy, chose ready-made questions
                               String focus) {               // notes only: WEAK = revise weak sections, NEW = untried ones

        boolean readyMadeOk() {
            return allowStandard != null && allowStandard;
        }

        boolean exam() {
            return "EXAM".equalsIgnoreCase(style);
        }
    }

    /** Study without an upload: a subject (e.g. "Operating Systems"), plus how to be asked. */
    public record SubjectRequest(String subject, String topic, Integer count, String style,
                                 Integer twoMark, Integer fiveMark, Integer tenMark, Boolean allowStandard) {

        StartRequest how() {
            return new StartRequest(topic, count, style, twoMark, fiveMark, tenMark, null, allowStandard, null);
        }
    }
}
