package com.righthand.skill.repository.run;

import com.righthand.skill.entity.run.SkillRunEventEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillRunEventRepository extends JpaRepository<SkillRunEventEntity, Long> {
    @Query("select coalesce(max(event.seq), 0) from SkillRunEventEntity event where event.runId = :runId")
    long findMaxSeq(@Param("runId") long runId);

    List<SkillRunEventEntity> findByRunIdAndSeqGreaterThanOrderBySeqAsc(
            long runId, long afterSeq, Pageable pageable);

    List<SkillRunEventEntity> findByRunIdOrderBySeqAsc(long runId);

    boolean existsByRunId(long runId);
}
