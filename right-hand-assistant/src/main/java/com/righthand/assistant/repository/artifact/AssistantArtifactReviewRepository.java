package com.righthand.assistant.repository.artifact;

import com.righthand.assistant.entity.artifact.AssistantArtifactReviewEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantArtifactReviewRepository extends JpaRepository<AssistantArtifactReviewEntity, Long> {
    Page<AssistantArtifactReviewEntity> findByArtifactIdOrderByIdDesc(long artifactId, Pageable pageable);
}
