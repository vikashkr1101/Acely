package com.preppal.interview.dto;

import com.preppal.interview.InterviewMode;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReportDto(
        UUID id,
        String role,
        InterviewMode mode,
        String interviewType,
        String experienceLevel,
        String scoringMode,
        String difficulty,
        boolean checkpoint,
        String track,
        String stack,
        boolean estimated,
        Integer overallScore,
        String summary,
        int communication,
        int technical,
        int clarity,
        int relevance,
        List<DimensionScoreDto> dimensions,
        Integer nervesBefore,
        Integer nervesAfter,
        Instant createdAt,
        List<String> strengths,
        List<String> focus,
        List<String> patterns,
        List<RecommendationDto> recommendations,
        List<QuestionDto> questions,
        String origin,          // null | RESUME | NOTES
        UUID documentId) {
}
