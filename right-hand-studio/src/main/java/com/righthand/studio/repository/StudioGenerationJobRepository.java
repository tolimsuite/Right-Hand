package com.righthand.studio.repository;

import com.righthand.studio.entity.StudioGenerationJobEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudioGenerationJobRepository extends JpaRepository<StudioGenerationJobEntity, Long> {
    Optional<StudioGenerationJobEntity> findByOwnerUserIdAndClientRequestId(
            long ownerUserId, String clientRequestId);

    Optional<StudioGenerationJobEntity> findByGenerationTaskId(long generationTaskId);

    boolean existsByGenerationTaskId(long generationTaskId);

    Page<StudioGenerationJobEntity> findByEpisodeIdOrderByCreatedAtDescIdDesc(
            long episodeId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from StudioGenerationJobEntity job where job.id = :jobId")
    Optional<StudioGenerationJobEntity> findByIdForUpdate(@Param("jobId") long jobId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select job from StudioGenerationJobEntity job where job.generationTaskId = :taskId")
    Optional<StudioGenerationJobEntity> findByGenerationTaskIdForUpdate(@Param("taskId") long taskId);
}
