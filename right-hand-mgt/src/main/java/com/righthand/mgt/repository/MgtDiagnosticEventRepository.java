package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtDiagnosticEventEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtDiagnosticEventRepository extends JpaRepository<MgtDiagnosticEventEntity, Long> {
    Page<MgtDiagnosticEventEntity> findBySeverityOrderByCreatedAtDescIdDesc(String severity, Pageable pageable);

    Page<MgtDiagnosticEventEntity> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    long countBySeverity(String severity);
}
