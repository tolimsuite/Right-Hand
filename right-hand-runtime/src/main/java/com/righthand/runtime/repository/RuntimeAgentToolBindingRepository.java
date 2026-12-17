package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeAgentToolBindingEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeAgentToolBindingRepository extends JpaRepository<RuntimeAgentToolBindingEntity, Long> {
    List<RuntimeAgentToolBindingEntity> findByAgentVersionIdOrderByToolCodeAsc(long agentVersionId);
}
