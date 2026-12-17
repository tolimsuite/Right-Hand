package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeAgentDraftEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuntimeAgentDraftRepository extends JpaRepository<RuntimeAgentDraftEntity, Long> {
    Optional<RuntimeAgentDraftEntity> findByAgentIdAndOwnerUserId(long agentId, long ownerUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select draft from RuntimeAgentDraftEntity draft where draft.id = :id")
    Optional<RuntimeAgentDraftEntity> findByIdForUpdate(@Param("id") long id);
}
