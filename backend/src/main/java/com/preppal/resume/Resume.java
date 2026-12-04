package com.preppal.resume;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** A user's resume — the parsed text only (contact details redacted), never the file. One per user. */
@Entity
@Table(name = "resumes")
@Getter
@Setter
@NoArgsConstructor
public class Resume {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "file_name")
    private String fileName;

    /** The role this resume is aimed at, as read by the AI — used as the role of a defense session. */
    @Column(name = "headline_role")
    private String headlineRole;

    @Column(columnDefinition = "text", nullable = false)
    private String content;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Resume(UUID userId) {
        this.userId = userId;
    }
}
