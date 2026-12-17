package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeRunEventEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RuntimeRunEventRepository extends JpaRepository<RuntimeRunEventEntity, Long> {
    @Query("select coalesce(max(event.seq), 0) from RuntimeRunEventEntity event where event.runId = :runId")
    long findMaxSeq(@Param("runId") long runId);

    List<RuntimeRunEventEntity> findByRunIdAndSeqGreaterThanOrderBySeqAsc(
            long runId, long afterSeq, Pageable pageable);

    List<RuntimeRunEventEntity> findByRunIdOrderBySeqAsc(long runId);
}
