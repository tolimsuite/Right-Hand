package com.righthand.runtime.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeAgentToolBindingRepository extends JpaRepository<RuntimeAgentToolBindingEntity, Long> {
    List<RuntimeAgentToolBindingEntity> findByAgentVersionIdOrderByToolCodeAsc(long agentVersionId);
}
