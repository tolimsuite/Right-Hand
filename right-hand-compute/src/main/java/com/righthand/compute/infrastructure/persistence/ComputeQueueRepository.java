package com.righthand.compute.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ComputeQueueRepository
        extends JpaRepository<ComputeQueueEntity, Long>, JpaSpecificationExecutor<ComputeQueueEntity> {
    Optional<ComputeQueueEntity> findByReservationId(long reservationId);

    long countByPoolCodeAndEngineAndTaskKindAndIdLessThan(
            String poolCode, String engine, String taskKind, long id);

    Optional<ComputeQueueEntity> findFirstByPoolCodeAndEngineAndTaskKindOrderByIdAsc(
            String poolCode, String engine, String taskKind);
}
