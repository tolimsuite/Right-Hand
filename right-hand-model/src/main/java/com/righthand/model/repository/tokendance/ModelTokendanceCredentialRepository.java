package com.righthand.model.repository.tokendance;

import com.righthand.model.entity.tokendance.ModelTokendanceCredentialEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelTokendanceCredentialRepository extends JpaRepository<ModelTokendanceCredentialEntity, Long> {
    Optional<ModelTokendanceCredentialEntity> findFirstByProviderIdAndStatusOrderByCredentialVersionDesc(Long providerId, String status);
    Optional<ModelTokendanceCredentialEntity> findTopByProviderIdOrderByCredentialVersionDesc(Long providerId);
    long countByProviderId(Long providerId);
}
