package com.righthand.assistant.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantArtifactAdoptionRepository extends JpaRepository<AssistantArtifactAdoptionEntity, Long> {
    Optional<AssistantArtifactAdoptionEntity> findByOwnerUserIdAndClientRequestId(
            long ownerUserId, String clientRequestId);

    long countByArtifactId(long artifactId);
}
