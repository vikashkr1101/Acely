package com.preppal.plan;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** One "Upcoming Interview" plan: the job, when the interview is, and the brief one AI call produced. */
@Entity
@Table(name = "interview_plans")
@Getter
@Setter
@NoArgsConstructor
public class InterviewPlan {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String role;

    private String company;

    @Column(columnDefinition = "text", nullable = false)
    private String jd;

    /** When the interview is: 0 today · 1 tomorrow · 3 in a few days · 7 next week or later. A later one gets a fuller plan. */
    @Column(name = "days_left", nullable = false)
    private int daysLeft;

    @Column(name = "used_resume", nullable = false)
    private boolean usedResume;

    @Column(name = "ready_made", nullable = false)
    private boolean readyMade;

    /** The {@link com.preppal.ai.InterviewBrief}, as JSON. */
    @Column(name = "brief_json", columnDefinition = "text", nullable = false)
    private String briefJson;

    @Column(name = "source_hash", nullable = false)
    private String sourceHash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
