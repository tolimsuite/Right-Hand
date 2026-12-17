package com.righthand.assistant.repository.run;

import com.righthand.assistant.entity.run.AssistantApprovalEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantApprovalRepository extends JpaRepository<AssistantApprovalEntity, Long> {
    Optional<AssistantApprovalEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select approval from AssistantApprovalEntity approval where approval.id = :id")
    Optional<AssistantApprovalEntity> findByIdForUpdate(@Param("id") long id);
}
