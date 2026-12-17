package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelConnectionEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelConnectionRepository extends JpaRepository<ModelConnectionEntity, Long> {
    List<ModelConnectionEntity> findByModelIdOrderByRevisionDesc(Long modelId);
    Optional<ModelConnectionEntity> findFirstByModelIdOrderByRevisionDesc(Long modelId);
    Optional<ModelConnectionEntity> findByIdAndModelId(Long id, Long modelId);
    boolean existsByModelIdAndRevision(Long modelId, Integer revision);
    long countByModelId(Long modelId);
}
