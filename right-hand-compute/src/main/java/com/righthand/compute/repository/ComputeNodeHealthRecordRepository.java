package com.righthand.compute.repository;

import com.righthand.compute.entity.ComputeNodeHealthRecordEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComputeNodeHealthRecordRepository extends JpaRepository<ComputeNodeHealthRecordEntity, Long> {
    Page<ComputeNodeHealthRecordEntity> findByNodeIdOrderByCheckedAtDescIdDesc(long nodeId, Pageable pageable);
}
