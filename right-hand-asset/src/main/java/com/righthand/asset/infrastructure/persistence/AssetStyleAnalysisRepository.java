package com.righthand.asset.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetStyleAnalysisRepository extends JpaRepository<AssetStyleAnalysisEntity, Long> {
    Optional<AssetStyleAnalysisEntity> findByOwnerUserIdAndRequestId(long ownerUserId, String requestId);

    Optional<AssetStyleAnalysisEntity> findFirstByOwnerUserIdAndStatusOrderByIdDesc(long ownerUserId, String status);

    Page<AssetStyleAnalysisEntity> findByOwnerUserIdOrderByCreatedAtDescIdDesc(long ownerUserId, Pageable pageable);

    Optional<AssetStyleAnalysisEntity> findByIdAndOwnerUserId(long id, long ownerUserId);
}
