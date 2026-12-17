package com.righthand.compute.repository;

import com.righthand.compute.domain.ComputeNodeState;
import com.righthand.compute.entity.ComputeNodeEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ComputeNodeRepository
        extends JpaRepository<ComputeNodeEntity, Long>, JpaSpecificationExecutor<ComputeNodeEntity> {
    Optional<ComputeNodeEntity> findByIdAndDeletedAtIsNull(long id);

    List<ComputeNodeEntity> findByStateAndDeletedAtIsNullOrderByIdAsc(ComputeNodeState state);

    List<ComputeNodeEntity> findByStateAndPoolCodeAndDeletedAtIsNullOrderByIdAsc(ComputeNodeState state, String poolCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select node from ComputeNodeEntity node where node.id = :id and node.deletedAt is null")
    Optional<ComputeNodeEntity> findByIdForUpdate(@Param("id") long id);
}
