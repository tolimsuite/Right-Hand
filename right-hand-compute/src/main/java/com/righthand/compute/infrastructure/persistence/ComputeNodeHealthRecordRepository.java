package com.righthand.compute.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComputeNodeHealthRecordRepository extends JpaRepository<ComputeNodeHealthRecordEntity, Long> {
    Page<ComputeNodeHealthRecordEntity> findByNodeIdOrderByCheckedAtDescIdDesc(long nodeId, Pageable pageable);
}
