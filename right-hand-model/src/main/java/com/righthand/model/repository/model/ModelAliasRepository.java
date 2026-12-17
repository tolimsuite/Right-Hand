package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelAliasEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelAliasRepository extends JpaRepository<ModelAliasEntity, Long> {
    Optional<ModelAliasEntity> findByLegacyModelCode(String legacyModelCode);
    boolean existsByLegacyModelCode(String legacyModelCode);
    boolean existsByLegacyModelCodeAndIdNot(String legacyModelCode, Long id);
    Page<ModelAliasEntity> findAllByOrderByIdDesc(Pageable pageable);
    Page<ModelAliasEntity> findByModelIdOrderByIdDesc(Long modelId, Pageable pageable);
    List<ModelAliasEntity> findByModelId(Long modelId);
    long countByModelId(Long modelId);
}
