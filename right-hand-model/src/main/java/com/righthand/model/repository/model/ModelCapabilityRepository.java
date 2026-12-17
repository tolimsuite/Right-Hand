package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelCapabilityEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelCapabilityRepository extends JpaRepository<ModelCapabilityEntity, Long> {
    List<ModelCapabilityEntity> findByModelIdOrderBySortOrderAscIdAsc(Long modelId);
    Optional<ModelCapabilityEntity> findByIdAndModelId(Long id, Long modelId);
    boolean existsByModelIdAndCapabilityCode(Long modelId, String capabilityCode);
    ModelCapabilityEntity findByModelIdAndCapabilityCode(Long modelId, String capabilityCode);
    long countByModelId(Long modelId);
    void deleteByModelId(Long modelId);
}
