package com.righthand.assistant.repository.artifact;

import com.righthand.assistant.entity.artifact.AssistantArtifactSourceEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantArtifactSourceRepository extends JpaRepository<AssistantArtifactSourceEntity, Long> {
    List<AssistantArtifactSourceEntity> findByArtifactIdOrderByIdAsc(long artifactId);

    Page<AssistantArtifactSourceEntity> findByArtifactIdOrderByIdAsc(long artifactId, Pageable pageable);

    Optional<AssistantArtifactSourceEntity> findByIdAndArtifactId(long id, long artifactId);
}
