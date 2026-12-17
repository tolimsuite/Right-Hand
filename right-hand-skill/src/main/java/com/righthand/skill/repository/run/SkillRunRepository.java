package com.righthand.skill.repository.run;

import com.righthand.skill.entity.run.SkillRunEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillRunRepository extends JpaRepository<SkillRunEntity, Long>, JpaSpecificationExecutor<SkillRunEntity> {
    Optional<SkillRunEntity> findByOwnerUserIdAndClientRequestId(long ownerUserId, String clientRequestId);

    Page<SkillRunEntity> findByOwnerUserIdOrderByCreatedAtDescIdDesc(long ownerUserId, Pageable pageable);

    @Query("select run.id from SkillRunEntity run "
            + "where run.status = 'RUNNING' and run.updatedAt < :cutoff "
            + "order by run.id asc")
    List<Long> findStuckRunIds(@Param("cutoff") Instant cutoff, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select run from SkillRunEntity run where run.id = :id")
    Optional<SkillRunEntity> findByIdForUpdate(@Param("id") long id);
}
