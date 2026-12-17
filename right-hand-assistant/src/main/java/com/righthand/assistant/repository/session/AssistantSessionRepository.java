package com.righthand.assistant.repository.session;

import com.righthand.assistant.entity.session.AssistantSessionEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantSessionRepository extends JpaRepository<AssistantSessionEntity, Long> {
    Page<AssistantSessionEntity> findByOwnerUserIdOrderByUpdatedAtDescIdDesc(long ownerUserId, Pageable pageable);

    Page<AssistantSessionEntity> findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            long ownerUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AssistantSessionEntity session where session.id = :id")
    Optional<AssistantSessionEntity> findByIdForUpdate(@Param("id") long id);
}
