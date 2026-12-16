package com.righthand.runtime.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeAgentSkillBindingRepository extends JpaRepository<RuntimeAgentSkillBindingEntity, Long> {
    List<RuntimeAgentSkillBindingEntity> findByAgentVersionIdOrderBySkillIdAsc(long agentVersionId);

    boolean existsBySkillId(long skillId);
}
