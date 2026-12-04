package com.preppal.plan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewPlanRepository extends JpaRepository<InterviewPlan, UUID> {

    List<InterviewPlan> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<InterviewPlan> findByIdAndUserId(UUID id, UUID userId);

    /** The same job, resume and time asked for again: the saved plan is reused, at no cost. */
    Optional<InterviewPlan> findFirstByUserIdAndSourceHashOrderByCreatedAtDesc(UUID userId, String sourceHash);

    /** Plans made this month, for the monthly allowance (each counts as more than one session). */
    long countByUserIdAndCreatedAtGreaterThanEqual(UUID userId, Instant from);
}
