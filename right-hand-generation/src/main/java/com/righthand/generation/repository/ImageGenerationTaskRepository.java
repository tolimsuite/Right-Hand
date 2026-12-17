package com.righthand.generation.repository;

import com.righthand.generation.entity.ImageGenerationTaskEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImageGenerationTaskRepository extends JpaRepository<ImageGenerationTaskEntity, Long> {
    Optional<ImageGenerationTaskEntity> findByOwnerUserIdAndIdempotencyKey(long ownerUserId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from ImageGenerationTaskEntity task where task.id = :id")
    Optional<ImageGenerationTaskEntity> findByIdForUpdate(@Param("id") long id);

    List<ImageGenerationTaskEntity> findByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(
            String status, Instant now, Pageable pageable);

    @Query("select task.id from ImageGenerationTaskEntity task "
            + "where (task.status = 'PROCESSING' and task.updatedAt < :cutoff) "
            + "or (task.status = 'FAILED' and task.billingStatus = 'FROZEN') "
            + "order by task.id asc")
    List<Long> findRecoverableTaskIds(@Param("cutoff") Instant cutoff, Pageable pageable);
}
