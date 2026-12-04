package com.preppal.interview.dto;

import com.preppal.interview.InterviewMode;
import com.preppal.interview.InterviewSession;
import com.preppal.interview.SessionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record InterviewDto(
        UUID id,
        String role,
        InterviewMode mode,
        SessionStatus status,
        String scoringMode,
        boolean checkpoint,
        Integer overallScore,
        String summary,
        Instant createdAt,
        List<QuestionDto> questions,
        String interviewType,
        String origin,          // null | RESUME (Resume Defense) | NOTES (Study)
        UUID documentId) {

    public static InterviewDto from(InterviewSession s) {
        return from(s, Map.of());
    }

    /** {@code sources}: question id → what it is grounded in (only present for resume / notes questions). */
    public static InterviewDto from(InterviewSession s, Map<UUID, SourceDto> sources) {
        return new InterviewDto(
                s.getId(), s.getRole(), s.getMode(), s.getStatus(),
                s.getScoringMode() == null ? null : s.getScoringMode().name(),
                s.isCheckpoint(),
                s.getOverallScore(), s.getSummary(), s.getCreatedAt(),
                s.getQuestions().stream().map(q -> QuestionDto.from(q, sources.get(q.getId()))).toList(),
                s.getInterviewType() == null ? null : s.getInterviewType().name(),
                s.getOrigin(), s.getDocumentId());
    }
}
