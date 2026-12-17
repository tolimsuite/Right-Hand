package com.righthand.audit.repository;

import com.righthand.audit.entity.AuditLogEntity;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {
    Page<AuditLogEntity> findAllByOrderByOccurredAtDescIdDesc(Pageable pageable);

    Page<AuditLogEntity> findByActorUserIdOrderByOccurredAtDescIdDesc(long actorUserId, Pageable pageable);

    @Modifying
    @Query("delete from AuditLogEntity auditLog where auditLog.occurredAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
