package com.righthand.model.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelChannelRepository extends JpaRepository<ModelChannelEntity, Long>, JpaSpecificationExecutor<ModelChannelEntity> {
    List<ModelChannelEntity> findByModelIdAndEnabledTrueOrderByPriorityDescWeightDescIdAsc(Long modelId);
    List<ModelChannelEntity> findByModelId(Long modelId);
    List<ModelChannelEntity> findByProviderId(Long providerId);
    Page<ModelChannelEntity> findAllByOrderByIdDesc(Pageable pageable);
    Page<ModelChannelEntity> findByModelIdOrderByIdDesc(Long modelId, Pageable pageable);
    Page<ModelChannelEntity> findByProviderIdOrderByIdDesc(Long providerId, Pageable pageable);
    boolean existsByNameAndIdNot(String name, Long id);
    boolean existsByName(String name);
    long countByModelIdAndEnabledTrue(Long modelId);
    long countByProviderId(Long providerId);
}
