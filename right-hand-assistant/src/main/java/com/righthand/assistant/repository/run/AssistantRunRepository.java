package com.righthand.assistant.repository.run;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantRunRepository extends JpaRepository<AssistantRunEntity, Long> {
    Optional<AssistantRunEntity> findByUserMessageId(long userMessageId);

    Optional<AssistantRunEntity> findByIdAndSessionId(long id, long sessionId);

    Optional<AssistantRunEntity> findByIdAndSessionIdAndKind(long id, long sessionId, String kind);

    Page<AssistantRunEntity> findBySessionIdOrderByCreatedAtDescIdDesc(long sessionId, Pageable pageable);

    List<AssistantRunEntity> findBySessionId(long sessionId);

    long countBySessionId(long sessionId);

    boolean existsBySessionIdAndStatusIn(long sessionId, Collection<String> statuses);

    @Query("select run from AssistantRunEntity run "
            + "where (:status is null or run.status = :status) "
            + "and (:sessionId is null or run.sessionId = :sessionId) "
            + "and (:ownerUserId is null or run.ownerUserId = :ownerUserId) "
            + "order by run.createdAt desc, run.id desc")
    Page<AssistantRunEntity> search(
            @Param("status") String status,
            @Param("sessionId") Long sessionId,
            @Param("ownerUserId") Long ownerUserId,
            Pageable pageable);

    Page<AssistantRunEntity> findBySessionIdAndKindOrderByCreatedAtDescIdDesc(
            long sessionId, String kind, Pageable pageable);

    @Query("select run.id from AssistantRunEntity run "
            + "where run.status = 'RUNNING' and run.updatedAt < :cutoff "
            + "order by run.id asc")
    List<Long> findStuckRunIds(@Param("cutoff") Instant cutoff, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from AssistantRunEntity run where run.id = :id")
    Optional<AssistantRunEntity> findByIdForUpdate(@Param("id") long id);
}
