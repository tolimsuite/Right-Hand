package com.righthand.assistant.repository.command;

import com.righthand.assistant.entity.command.AssistantCommandEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantCommandRepository extends JpaRepository<AssistantCommandEntity, Long> {
    Optional<AssistantCommandEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);

    Optional<AssistantCommandEntity> findByIdAndOwnerUserId(long id, long ownerUserId);

    Page<AssistantCommandEntity> findByOwnerUserIdOrderByIdDesc(long ownerUserId, Pageable pageable);

    Page<AssistantCommandEntity> findByOwnerUserIdAndSessionIdOrderByIdDesc(
            long ownerUserId, long sessionId, Pageable pageable);

    Page<AssistantCommandEntity> findByOwnerUserIdAndSessionIdAndStatusOrderByIdDesc(
            long ownerUserId, long sessionId, String status, Pageable pageable);

    Page<AssistantCommandEntity> findByOwnerUserIdAndStatusOrderByIdDesc(
            long ownerUserId, String status, Pageable pageable);
}
