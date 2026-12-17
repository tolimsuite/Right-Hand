package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelBusinessBindingEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelBusinessBindingRepository extends JpaRepository<ModelBusinessBindingEntity, Long>, JpaSpecificationExecutor<ModelBusinessBindingEntity> {
    List<ModelBusinessBindingEntity> findByFuncCodeOrderBySortOrderAscIdAsc(String funcCode);
    List<ModelBusinessBindingEntity> findByModelId(Long modelId);
    boolean existsByFuncCodeAndModelIdAndCapabilityCode(String funcCode, Long modelId, String capabilityCode);
    long countByModelId(Long modelId);
    void deleteByFuncCode(String funcCode);
}
