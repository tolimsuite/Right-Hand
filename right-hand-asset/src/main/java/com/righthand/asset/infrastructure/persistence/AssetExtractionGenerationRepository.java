package com.righthand.asset.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetExtractionGenerationRepository
        extends JpaRepository<AssetExtractionGenerationEntity, Long> {
    List<AssetExtractionGenerationEntity> findByJobIdOrderByIdAsc(long jobId);

    List<AssetExtractionGenerationEntity> findByGenerationTaskId(long generationTaskId);
}
