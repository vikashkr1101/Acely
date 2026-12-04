package com.preppal.resume;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface ResumeClaimRepository extends JpaRepository<ResumeClaim, UUID> {

    List<ResumeClaim> findByUserIdOrderByOrdinalAsc(UUID userId);

    /** Bulk delete (one statement) — questions that pointed at these claims keep their scores, unlinked (FK set null). */
    @Modifying
    @Query("delete from ResumeClaim c where c.userId = :userId")
    void deleteAllForUser(UUID userId);
}
