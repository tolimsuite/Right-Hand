package com.righthand.mgt.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtDiagnosticEventRepository extends JpaRepository<MgtDiagnosticEventEntity, Long> {
    Page<MgtDiagnosticEventEntity> findBySeverityOrderByCreatedAtDescIdDesc(String severity, Pageable pageable);

    Page<MgtDiagnosticEventEntity> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    long countBySeverity(String severity);
}
