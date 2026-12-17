package com.righthand.model.repository.provider;

import com.righthand.model.entity.provider.ModelProviderTaskEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelProviderTaskRepository extends JpaRepository<ModelProviderTaskEntity, Long> {
    Optional<ModelProviderTaskEntity> findByProviderIdAndTaskId(Long providerId, String taskId);
    Page<ModelProviderTaskEntity> findByProviderIdOrderByIdDesc(Long providerId, Pageable pageable);
    List<ModelProviderTaskEntity> findByProviderIdOrderByIdDesc(Long providerId);
}
