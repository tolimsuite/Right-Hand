package com.righthand.admin.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminDiagnosticEventRepository extends JpaRepository<AdminDiagnosticEventEntity, Long> {
    Page<AdminDiagnosticEventEntity> findBySeverityOrderByCreatedAtDescIdDesc(String severity, Pageable pageable);

    Page<AdminDiagnosticEventEntity> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    long countBySeverity(String severity);
}
