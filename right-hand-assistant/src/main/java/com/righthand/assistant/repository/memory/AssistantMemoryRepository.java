package com.righthand.assistant.repository.memory;

import com.righthand.assistant.entity.memory.AssistantMemoryEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssistantMemoryRepository extends JpaRepository<AssistantMemoryEntity, Long> {
    Page<AssistantMemoryEntity> findByOwnerUserIdOrderByCreatedAtDescIdDesc(
            long ownerUserId, Pageable pageable);

    Optional<AssistantMemoryEntity> findByIdAndOwnerUserId(long id, long ownerUserId);

    long countByOwnerUserId(long ownerUserId);
}
