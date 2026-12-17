package com.righthand.sandbox.repository;

import com.righthand.sandbox.domain.SandboxSessionState;
import com.righthand.sandbox.entity.SandboxSessionEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SandboxSessionRepository
        extends JpaRepository<SandboxSessionEntity, Long>, JpaSpecificationExecutor<SandboxSessionEntity> {
    List<SandboxSessionEntity> findByRuntimeRunIdOrderByCreatedAtDescIdDesc(long runtimeRunId);

    List<SandboxSessionEntity> findByAssistantRunIdOrderByCreatedAtDescIdDesc(long assistantRunId);

    Optional<SandboxSessionEntity>
            findFirstByAssistantRunIdAndOwnerUserIdAndStateOrderByCreatedAtDescIdDesc(
                    long assistantRunId, long ownerUserId, SandboxSessionState state);

    List<SandboxSessionEntity> findByStateInAndExpiresAtLessThanEqualOrderByIdAsc(
            Collection<SandboxSessionState> states, Instant now, Pageable pageable);
}
