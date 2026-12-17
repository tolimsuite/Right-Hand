package com.righthand.compute.repository;

import com.righthand.compute.domain.ComputeReservationState;
import com.righthand.compute.entity.ComputeReservationEntity;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComputeReservationRepository
        extends JpaRepository<ComputeReservationEntity, Long>, JpaSpecificationExecutor<ComputeReservationEntity> {
    Optional<ComputeReservationEntity> findByRequestKey(String requestKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from ComputeReservationEntity reservation where reservation.id = :id")
    Optional<ComputeReservationEntity> findByIdForUpdate(@Param("id") long id);

    List<ComputeReservationEntity> findByNodeIdAndState(long nodeId, ComputeReservationState state);

    long countByNodeIdAndState(long nodeId, ComputeReservationState state);

    boolean existsByNodeIdAndStateIn(long nodeId, Collection<ComputeReservationState> states);

    long countByState(ComputeReservationState state);
}
