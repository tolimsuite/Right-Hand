package com.righthand.assistant.repository.stream;

import com.righthand.assistant.entity.stream.AssistantStreamDeltaEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssistantStreamDeltaRepository extends JpaRepository<AssistantStreamDeltaEntity, Long> {
    @Query("select coalesce(max(delta.seq), 0) from AssistantStreamDeltaEntity delta where delta.runId = :runId")
    Long findMaxSeq(@Param("runId") long runId);

    List<AssistantStreamDeltaEntity> findByRunIdAndSeqGreaterThanOrderBySeqAsc(
            long runId, long seq, Pageable pageable);
}
