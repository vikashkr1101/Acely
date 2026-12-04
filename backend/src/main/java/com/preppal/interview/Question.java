package com.preppal.interview;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "questions")
@Getter
@Setter
@NoArgsConstructor
public class Question {

    @Id
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private InterviewSession session;

    @Column(nullable = false)
    private int ordinal;

    @Column(name = "question_text", columnDefinition = "text", nullable = false)
    private String questionText;

    @Column(name = "answer_transcript", columnDefinition = "text")
    private String answerTranscript;

    @Column(columnDefinition = "text")
    private String feedback;

    @Column(name = "model_answer", columnDefinition = "text")
    private String modelAnswer;

    private Integer score;

    @Column(name = "initial_feedback_json", columnDefinition = "text")
    private String initialFeedbackJson;

    // ── engine fields (Phase 1; nullable so legacy questions stay valid) ──
    @Enumerated(EnumType.STRING)
    @Column(name = "question_type")
    private InterviewType questionType;

    /** Raw evaluator output for this answer: dimensions + evidence + overall (JSON). */
    @Column(name = "rubric_json", columnDefinition = "text")
    private String rubricJson;

    /** If this question is a retry, the id of the original question it re-attempts. */
    @Column(name = "retry_of")
    private UUID retryOf;

    /** If this question is an adaptive follow-up, the id of the question that prompted it. */
    @Column(name = "follow_up_of")
    private UUID followUpOf;

    /** The resume claim this question tests (Resume Defense / "use my resume"), if any. */
    @Column(name = "claim_id")
    private UUID claimId;

    /** The passage of the user's notes this question was asked from (Study), if any. */
    @Column(name = "source_chunk_id")
    private UUID sourceChunkId;

    /** Study "exam style": what this question is worth (2 / 5 / 10). Null = interview style. */
    private Integer marks;

    public Question(int ordinal, String questionText) {
        this.ordinal = ordinal;
        this.questionText = questionText;
    }

    /** Marks earned, to the nearest half mark, from the 0-100 score; null until scored or when it has no marks. */
    public Double marksAwarded() {
        return isEvaluated() ? awarded(marks, score) : null;
    }

    /** False for an answer that only has the offline placeholder score (no AI provider could evaluate it). */
    public boolean isEvaluated() {
        return score != null && rubricJson != null;
    }

    public static Double awarded(Integer marks, Integer score) {
        if (marks == null || score == null) return null;
        return Math.round(score * marks / 100.0 * 2) / 2.0;
    }

    public boolean isAnswered() {
        return answerTranscript != null;
    }
}
