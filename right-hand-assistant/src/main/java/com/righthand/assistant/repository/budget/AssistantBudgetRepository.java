package com.righthand.assistant.repository.budget;

import com.righthand.assistant.entity.budget.AssistantBudgetEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantBudgetRepository extends JpaRepository<AssistantBudgetEntity, Long> {
    Optional<AssistantBudgetEntity> findBySessionId(long sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select budget from AssistantBudgetEntity budget where budget.sessionId = :sessionId")
    Optional<AssistantBudgetEntity> findBySessionIdForUpdate(@Param("sessionId") long sessionId);

    Page<AssistantBudgetEntity> findAllByOrderByUpdatedAtDescIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select budget from AssistantBudgetEntity budget where budget.id = :id")
    Optional<AssistantBudgetEntity> findByIdForUpdate(@Param("id") long id);
}
