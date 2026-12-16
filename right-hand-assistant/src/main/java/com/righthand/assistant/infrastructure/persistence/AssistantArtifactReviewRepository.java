package com.righthand.assistant.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantArtifactReviewRepository extends JpaRepository<AssistantArtifactReviewEntity, Long> {
    Page<AssistantArtifactReviewEntity> findByArtifactIdOrderByIdDesc(long artifactId, Pageable pageable);
}
