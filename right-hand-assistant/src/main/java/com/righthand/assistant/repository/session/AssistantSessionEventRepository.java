package com.righthand.assistant.repository.session;

import com.righthand.assistant.entity.session.AssistantSessionEventEntity;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantSessionEventRepository extends JpaRepository<AssistantSessionEventEntity, Long> {
    Page<AssistantSessionEventEntity> findBySessionIdOrderByIdDesc(long sessionId, Pageable pageable);

    Page<AssistantSessionEventEntity> findBySessionIdAndEventTypeOrderByIdDesc(
            long sessionId, String eventType, Pageable pageable);

    Page<AssistantSessionEventEntity> findByRunIdOrderByIdAsc(long runId, Pageable pageable);

    List<AssistantSessionEventEntity> findByRunIdOrderByIdAsc(long runId);
}
