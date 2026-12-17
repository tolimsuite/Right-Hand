package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeAgentSkillBindingEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeAgentSkillBindingRepository extends JpaRepository<RuntimeAgentSkillBindingEntity, Long> {
    List<RuntimeAgentSkillBindingEntity> findByAgentVersionIdOrderBySkillIdAsc(long agentVersionId);

    boolean existsBySkillId(long skillId);
}
