package com.righthand.compute.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComputeNodeProbeRepository extends JpaRepository<ComputeNodeProbeEntity, Long> {
    Page<ComputeNodeProbeEntity> findByNodeIdOrderByCheckedAtDescIdDesc(long nodeId, Pageable pageable);
}
