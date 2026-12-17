package com.righthand.assistant.repository.run;

import com.righthand.assistant.entity.run.AssistantRunEntity;
import com.righthand.assistant.entity.run.AssistantToolCallEntity;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantToolCallRepository extends JpaRepository<AssistantToolCallEntity, Long> {
    List<AssistantToolCallEntity> findByRunIdOrderByIterationAsc(long runId);

    List<AssistantToolCallEntity> findByRunIdAndStatusIn(long runId, Collection<String> statuses);

    @Query("select call.runId from AssistantToolCallEntity call where call.id = :id")
    Optional<Long> findRunIdById(@Param("id") long id);

    @Query("select call from AssistantToolCallEntity call, AssistantRunEntity run "
            + "where call.runId = run.id and call.ownerUserId = :ownerUserId "
            + "and call.status = 'PENDING_APPROVAL' and run.status = 'WAITING_APPROVAL' "
            + "order by call.createdAt desc, call.id desc")
    Page<AssistantToolCallEntity> findPendingApprovalsForOwner(
            @Param("ownerUserId") long ownerUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select call from AssistantToolCallEntity call where call.id = :id")
    Optional<AssistantToolCallEntity> findByIdForUpdate(@Param("id") long id);
}
