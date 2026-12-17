package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeAgentVersionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeAgentVersionRepository extends JpaRepository<RuntimeAgentVersionEntity, Long> {
    List<RuntimeAgentVersionEntity> findByAgentIdOrderByCreatedAtDescIdDesc(long agentId);

    Page<RuntimeAgentVersionEntity> findByAgentIdOrderByCreatedAtDescIdDesc(long agentId, Pageable pageable);

    Optional<RuntimeAgentVersionEntity> findByIdAndAgentId(long id, long agentId);

    boolean existsByAgentIdAndVersion(long agentId, String version);

    boolean existsByAgentIdAndPackageDigest(long agentId, String packageDigest);
}
