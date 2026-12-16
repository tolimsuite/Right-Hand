package com.righthand.assistant.infrastructure.persistence;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantArtifactRepository extends JpaRepository<AssistantArtifactEntity, Long> {
    Page<AssistantArtifactEntity> findBySessionIdOrderByIdDesc(long sessionId, Pageable pageable);

    Page<AssistantArtifactEntity> findBySessionIdAndKindOrderByIdDesc(long sessionId, String kind, Pageable pageable);

    List<AssistantArtifactEntity> findBySeriesKeyOrderByEpisodeIndexAscIdAsc(String seriesKey);

    long countBySeriesKey(String seriesKey);
}
