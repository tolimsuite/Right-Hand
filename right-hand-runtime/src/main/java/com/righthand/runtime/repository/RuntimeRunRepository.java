package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeRunEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RuntimeRunRepository
        extends JpaRepository<RuntimeRunEntity, Long>, JpaSpecificationExecutor<RuntimeRunEntity> {
    Optional<RuntimeRunEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);
}
