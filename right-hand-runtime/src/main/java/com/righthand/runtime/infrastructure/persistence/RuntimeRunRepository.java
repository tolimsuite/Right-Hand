package com.righthand.runtime.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RuntimeRunRepository
        extends JpaRepository<RuntimeRunEntity, Long>, JpaSpecificationExecutor<RuntimeRunEntity> {
    Optional<RuntimeRunEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);
}
