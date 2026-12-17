package com.righthand.studio.repository;

import com.righthand.studio.entity.StudioStageDocumentEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudioStageDocumentRepository extends JpaRepository<StudioStageDocumentEntity, Long> {
    Optional<StudioStageDocumentEntity> findByEpisodeIdAndStage(long episodeId, String stage);

    List<StudioStageDocumentEntity> findByEpisodeId(long episodeId);
}
