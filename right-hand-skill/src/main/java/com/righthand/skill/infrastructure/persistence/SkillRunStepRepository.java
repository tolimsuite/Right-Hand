package com.righthand.skill.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillRunStepRepository extends JpaRepository<SkillRunStepEntity, Long> {
    List<SkillRunStepEntity> findByRunIdOrderByStepNoAsc(long runId);
}
