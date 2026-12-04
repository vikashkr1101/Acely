package com.preppal.interview;

import java.util.List;
import java.util.UUID;

/**
 * A ready-made practice session whose questions were written elsewhere (Resume Defense, Study) and
 * each tie back to what they're grounded in. {@link InterviewService#createPlanned} turns it into a
 * normal session, so answering, scoring, retries and the report all work exactly as for any practice.
 *
 * @param type   the session's single rubric type, or null when each question carries its own
 * @param origin RESUME (Resume Defense) | NOTES (Study, from uploaded notes) | SUBJECT (Study, a subject with no upload)
 */
public record SessionPlan(String role, InterviewType type, ExperienceLevel level, String origin,
                          UUID documentId, List<Item> items) {

    /** @param marks exam-style marks for this question (2 / 5 / 10), or null for interview style */
    public record Item(String text, InterviewType type, UUID claimId, UUID chunkId, Integer marks) {

        public Item(String text, InterviewType type, UUID claimId, UUID chunkId) {
            this(text, type, claimId, chunkId, null);
        }
    }
}
