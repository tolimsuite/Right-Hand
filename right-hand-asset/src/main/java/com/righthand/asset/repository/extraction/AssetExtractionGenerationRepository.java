package com.righthand.asset.repository.extraction;

import com.righthand.asset.entity.extraction.AssetExtractionGenerationEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetExtractionGenerationRepository
        extends JpaRepository<AssetExtractionGenerationEntity, Long> {
    List<AssetExtractionGenerationEntity> findByJobIdOrderByIdAsc(long jobId);

    List<AssetExtractionGenerationEntity> findByGenerationTaskId(long generationTaskId);
}
