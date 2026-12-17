package com.righthand.skill.repository.skill;

import com.righthand.skill.entity.skill.SkillDependencyEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillDependencyRepository extends JpaRepository<SkillDependencyEntity, Long> {
    List<SkillDependencyEntity> findBySkillVersionIdOrderByRelationKeyAscIdAsc(long skillVersionId);

    boolean existsByChildSkillId(long childSkillId);
}
