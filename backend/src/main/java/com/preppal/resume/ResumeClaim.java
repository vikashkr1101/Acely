package com.preppal.resume;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

/** One line of a resume an interviewer would test — a project, a skill, a job, or a result. */
@Entity
@Table(name = "resume_claims")
@Getter
@Setter
@NoArgsConstructor
public class ResumeClaim {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private int ordinal;

    /** PROJECT | SKILL | EXPERIENCE | ACHIEVEMENT */
    @Column(nullable = false)
    private String kind;

    @Column(nullable = false)
    private String label;

    @Column(columnDefinition = "text")
    private String detail;

    /** The user chose not to be asked about this highlight. Kept, never asked, can be shown again. */
    @Column(nullable = false)
    private boolean hidden = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ResumeClaim(UUID userId, int ordinal, String kind, String label, String detail) {
        this.userId = userId;
        this.ordinal = ordinal;
        this.kind = kind;
        this.label = label;
        this.detail = detail;
    }

    /** A skill is judged on technical correctness; everything else on whether they truly own it. */
    public boolean isSkill() {
        return "SKILL".equals(kind);
    }

    /** One line for a prompt: what the resume says. */
    public String line() {
        return label + (detail == null || detail.isBlank() ? "" : ": " + detail);
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = Instant.now();
    }
}
