package com.righthand.skill.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StyleAnalysisRepository extends JpaRepository<StyleAnalysisEntity, Long> {
    Optional<StyleAnalysisEntity> findByOwnerUserIdAndRequestId(long ownerUserId, String requestId);

    Optional<StyleAnalysisEntity> findFirstByOwnerUserIdOrderByUpdatedAtDescIdDesc(long ownerUserId);

    Optional<StyleAnalysisEntity> findByIdAndOwnerUserId(long id, long ownerUserId);
}
