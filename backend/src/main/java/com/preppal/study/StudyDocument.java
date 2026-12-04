package com.preppal.study;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/** A set of notes a user uploaded to be quizzed on. Only the text is kept (as chunks) — never the file. */
@Entity
@Table(name = "documents")
@Getter
@Setter
@NoArgsConstructor
public class StudyDocument {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private String title;

    @Column(name = "char_count", nullable = false)
    private int charCount;

    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    /** False when embeddings couldn't be made — topic search then runs on keywords alone. */
    @Column(nullable = false)
    private boolean embedded;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public StudyDocument(UUID userId, String title, int charCount, int chunkCount) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.title = title;
        this.charCount = charCount;
        this.chunkCount = chunkCount;
        this.createdAt = Instant.now();
    }
}
