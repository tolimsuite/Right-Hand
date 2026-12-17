package com.righthand.model.repository.channel;

import com.righthand.model.entity.channel.ModelPoolBindingEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelPoolBindingRepository extends JpaRepository<ModelPoolBindingEntity, Long>, JpaSpecificationExecutor<ModelPoolBindingEntity> {
    List<ModelPoolBindingEntity> findByPoolIdOrderBySortOrderAscIdAsc(Long poolId);
    List<ModelPoolBindingEntity> findByModelId(Long modelId);
    List<ModelPoolBindingEntity> findByPoolIdIn(Collection<Long> poolIds);
    boolean existsByPoolIdAndModelId(Long poolId, Long modelId);
    Optional<ModelPoolBindingEntity> findByPoolIdAndModelId(Long poolId, Long modelId);
    long countByPoolId(Long poolId);
    List<ModelPoolBindingEntity> findByModelIdIn(Collection<Long> modelIds);
}
