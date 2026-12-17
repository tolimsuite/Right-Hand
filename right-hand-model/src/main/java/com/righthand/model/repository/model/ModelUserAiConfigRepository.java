package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelUserAiConfigEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelUserAiConfigRepository extends JpaRepository<ModelUserAiConfigEntity, Long>, JpaSpecificationExecutor<ModelUserAiConfigEntity> {
    Optional<ModelUserAiConfigEntity> findByUserIdAndProviderId(Long userId, Long providerId);
    boolean existsByUserIdAndProviderId(Long userId, Long providerId);
}
