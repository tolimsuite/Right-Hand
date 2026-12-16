package com.righthand.assistant.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantSourceImportRepository extends JpaRepository<AssistantSourceImportEntity, Long> {
    Optional<AssistantSourceImportEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);

    Page<AssistantSourceImportEntity> findBySessionIdOrderByIdDesc(long sessionId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sourceImport from AssistantSourceImportEntity sourceImport where sourceImport.id = :id")
    Optional<AssistantSourceImportEntity> findByIdForUpdate(@Param("id") long id);
}
