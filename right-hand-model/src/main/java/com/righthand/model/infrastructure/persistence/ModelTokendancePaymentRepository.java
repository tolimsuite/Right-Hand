package com.righthand.model.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelTokendancePaymentRepository extends JpaRepository<ModelTokendancePaymentEntity, Long> {
    Optional<ModelTokendancePaymentEntity> findByIdAndProviderId(Long id, Long providerId);
    Optional<ModelTokendancePaymentEntity> findByProviderIdAndAdminUserIdAndRequestHash(Long providerId, Long adminUserId, String requestHash);
    Page<ModelTokendancePaymentEntity> findByProviderIdOrderByIdDesc(Long providerId, Pageable pageable);
}
