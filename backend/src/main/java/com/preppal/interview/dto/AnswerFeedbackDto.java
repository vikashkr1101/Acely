package com.preppal.interview.dto;

import com.preppal.ai.AnswerScore;
import com.preppal.interview.Question;

import java.util.UUID;

public record AnswerFeedbackDto(
        UUID questionId,
        boolean scored,
        int score,
        int communication,
        int technicalDepth,
        int relevance,
        int clarity,
        String feedback,
        String modelAnswer,
        QuestionDto followUp,
        SourceDto source,
        Integer marks,           // exam style: what the question is worth; null = interview style
        Double marksAwarded,     // exam style: marks earned (nearest half)
        boolean estimated) {     // true = no AI provider could evaluate it; the score is a placeholder

    public static AnswerFeedbackDto from(UUID questionId, AnswerScore s) {
        return new AnswerFeedbackDto(questionId, true, s.overall(),
                s.communication(), s.technicalDepth(), s.relevance(), s.clarity(),
                s.feedback(), s.modelAnswer(), null, null, null, null, s.estimated());
    }

    /** Interview mode: the answer is stored now and scored when the mock completes. */
    public static AnswerFeedbackDto pending(UUID questionId) {
        return new AnswerFeedbackDto(questionId, false, 0, 0, 0, 0, 0,
                "Saved: you'll get your results at the end.", "", null, null, null, null, false);
    }

    /** Same feedback, now carrying a live follow-up question to slot in after this one. */
    public AnswerFeedbackDto withFollowUp(QuestionDto fu) {
        return new AnswerFeedbackDto(questionId, scored, score, communication, technicalDepth,
                relevance, clarity, feedback, modelAnswer, fu, source, marks, marksAwarded, estimated);
    }

    /** Same feedback, now carrying the notes passage / resume line the answer was judged against. */
    public AnswerFeedbackDto withSource(SourceDto src) {
        return new AnswerFeedbackDto(questionId, scored, score, communication, technicalDepth,
                relevance, clarity, feedback, modelAnswer, followUp, src, marks, marksAwarded, estimated);
    }

    /** Same feedback, with the exam-style marks for a question that carries them. */
    public AnswerFeedbackDto withMarks(Question q) {
        return new AnswerFeedbackDto(questionId, scored, score, communication, technicalDepth,
                relevance, clarity, feedback, modelAnswer, followUp, source,
                q.getMarks(), q.marksAwarded(), estimated);
    }
}
