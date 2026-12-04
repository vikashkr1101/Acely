package com.preppal.interview;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface QuestionRepository extends JpaRepository<Question, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select q from Question q where q.id = :id and q.session.userId = :userId")
    java.util.Optional<Question> lockOwned(UUID id, UUID userId);

    // "rubricJson is not null" = the answer was really evaluated. When every AI provider is down an
    // answer gets a fixed placeholder score with no rubric; that must never move someone's progress.

    /** A user's evaluated questions that tested a resume claim, oldest first (the last one per claim is its current standing). */
    @Query("""
           select q from Question q join q.session s
           where s.userId = :userId and q.claimId is not null and q.score is not null and q.rubricJson is not null
           order by s.createdAt asc, q.ordinal asc""")
    List<Question> scoredClaimQuestions(UUID userId);

    /** A user's scored questions asked from their notes, oldest first (the last one per passage is its current standing). */
    @Query("""
           select q from Question q join q.session s
           where s.userId = :userId and q.sourceChunkId is not null and q.score is not null and q.rubricJson is not null
           order by s.createdAt asc, q.ordinal asc""")
    List<Question> scoredNotesQuestions(UUID userId);

    /** What a user has already been asked on a subject (Study without an upload), newest first — so the next round asks something new. */
    @Query("""
           select q.questionText from Question q join q.session s
           where s.userId = :userId and s.origin = 'SUBJECT' and lower(s.role) = lower(:subject)
             and q.followUpOf is null
           order by s.createdAt desc, q.ordinal asc""")
    List<String> askedOnSubject(UUID userId, String subject, org.springframework.data.domain.Pageable page);
}
