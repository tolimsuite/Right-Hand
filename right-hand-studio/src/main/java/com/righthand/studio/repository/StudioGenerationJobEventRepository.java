package com.righthand.studio.repository;

import com.righthand.studio.entity.StudioGenerationJobEventEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudioGenerationJobEventRepository
        extends JpaRepository<StudioGenerationJobEventEntity, Long> {
    @Query("select coalesce(max(event.seq), 0) from StudioGenerationJobEventEntity event "
            + "where event.jobId = :jobId")
    Long findMaxSeq(@Param("jobId") long jobId);

    List<StudioGenerationJobEventEntity> findByJobIdAndSeqGreaterThanOrderBySeqAsc(
            long jobId, long afterSeq, Pageable pageable);
}
