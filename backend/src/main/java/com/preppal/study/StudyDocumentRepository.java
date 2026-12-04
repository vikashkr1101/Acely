package com.preppal.study;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudyDocumentRepository extends JpaRepository<StudyDocument, UUID> {

    List<StudyDocument> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<StudyDocument> findByIdAndUserId(UUID id, UUID userId);

    long countByUserId(UUID userId);
}
