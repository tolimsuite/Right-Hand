package com.righthand.assistant.repository.input;

import com.righthand.assistant.entity.input.AssistantInputRequestEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantInputRequestRepository extends JpaRepository<AssistantInputRequestEntity, Long> {
    Page<AssistantInputRequestEntity> findBySessionIdOrderByIdDesc(long sessionId, Pageable pageable);

    Page<AssistantInputRequestEntity> findBySessionIdAndStatusOrderByIdDesc(
            long sessionId, String status, Pageable pageable);

    @Query("select request from AssistantInputRequestEntity request "
            + "where (:status is null or request.status = :status) "
            + "and (:runId is null or request.runId = :runId) "
            + "and (:ownerUserId is null or request.ownerUserId = :ownerUserId) "
            + "order by request.id desc")
    Page<AssistantInputRequestEntity> search(
            @Param("status") String status,
            @Param("runId") Long runId,
            @Param("ownerUserId") Long ownerUserId,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from AssistantInputRequestEntity request where request.id = :id")
    Optional<AssistantInputRequestEntity> findByIdForUpdate(@Param("id") long id);
}
