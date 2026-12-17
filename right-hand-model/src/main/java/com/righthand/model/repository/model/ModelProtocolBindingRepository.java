package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelProtocolBindingEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelProtocolBindingRepository extends JpaRepository<ModelProtocolBindingEntity, Long> {
    List<ModelProtocolBindingEntity> findByModelIdOrderBySortOrderAscIdAsc(Long modelId);
    Optional<ModelProtocolBindingEntity> findByIdAndModelId(Long id, Long modelId);
    boolean existsByModelIdAndCapabilityCodeAndBindingCode(Long modelId, String capabilityCode, String bindingCode);
    ModelProtocolBindingEntity findByModelIdAndCapabilityCodeAndBindingCode(Long modelId, String capabilityCode, String bindingCode);
    long countByModelId(Long modelId);
    void deleteByModelId(Long modelId);
}
