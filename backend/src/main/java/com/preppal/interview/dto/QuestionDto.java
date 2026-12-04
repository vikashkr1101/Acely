package com.preppal.interview.dto;

import com.preppal.interview.Question;

import java.util.List;
import java.util.UUID;

public record QuestionDto(
        UUID id,
        int ordinal,
        String text,
        boolean answered,
        String answer,
        String feedback,
        String modelAnswer,
        Integer score,
        String questionType,
        boolean followUp,
        List<DimensionScoreDto> dimensions,
        List<AttemptDto> attempts,
        SourceDto source,
        Integer marks,           // exam style: what the question is worth; null = interview style
        Double marksAwarded,     // exam style: marks earned (nearest half), null until scored
        boolean estimated) {     // answered, but no AI provider could evaluate it (placeholder score)

    /** Lightweight view (in-run interview) — no rubric breakdown or attempt history. */
    public static QuestionDto from(Question q) {
        return new QuestionDto(q.getId(), q.getOrdinal(), q.getQuestionText(),
                q.isAnswered(), q.getAnswerTranscript(), q.getFeedback(), q.getModelAnswer(), q.getScore(),
                q.getQuestionType() == null ? null : q.getQuestionType().name(),
                q.getFollowUpOf() != null,
                List.of(), List.of(), null, q.getMarks(), q.marksAwarded(), q.getScore() != null && !q.isEvaluated());
    }

    /** In-run view that also carries what the question is grounded in (notes passage / resume line). */
    public static QuestionDto from(Question q, SourceDto source) {
        return from(q).withSource(source);
    }

    public QuestionDto withSource(SourceDto src) {
        return new QuestionDto(id, ordinal, text, answered, answer, feedback, modelAnswer, score,
                questionType, followUp, dimensions, attempts, src, marks, marksAwarded, estimated);
    }

    /** Rich report view — carries the per-dimension evidence and the retry history. */
    public static QuestionDto forReport(Question q, List<DimensionScoreDto> dimensions, List<AttemptDto> attempts) {
        return new QuestionDto(q.getId(), q.getOrdinal(), q.getQuestionText(),
                q.isAnswered(), q.getAnswerTranscript(), q.getFeedback(), q.getModelAnswer(), q.getScore(),
                q.getQuestionType() == null ? null : q.getQuestionType().name(),
                q.getFollowUpOf() != null,
                dimensions, attempts, null, q.getMarks(), q.marksAwarded(), q.getScore() != null && !q.isEvaluated());
    }
}
