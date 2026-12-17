package com.righthand.sandbox.repository;

import com.righthand.sandbox.entity.SandboxExecutionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SandboxExecutionRepository extends JpaRepository<SandboxExecutionEntity, Long> {
    Page<SandboxExecutionEntity> findBySessionId(long sessionId, Pageable pageable);
}
