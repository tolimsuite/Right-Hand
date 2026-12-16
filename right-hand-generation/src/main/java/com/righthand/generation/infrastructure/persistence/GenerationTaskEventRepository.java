package com.righthand.generation.infrastructure.persistence;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GenerationTaskEventRepository extends JpaRepository<GenerationTaskEventEntity, Long> {
    @Query("select coalesce(max(event.seq), 0) from GenerationTaskEventEntity event where event.taskId = :taskId")
    Long findMaxSeq(@Param("taskId") long taskId);

    List<GenerationTaskEventEntity> findByTaskIdAndSeqGreaterThanOrderBySeqAsc(
            long taskId, long seq, Pageable pageable);
}
