package com.righthand.skill.repository.run;

import com.righthand.skill.entity.run.SkillRunStepEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillRunStepRepository extends JpaRepository<SkillRunStepEntity, Long> {
    List<SkillRunStepEntity> findByRunIdOrderByStepNoAsc(long runId);
}
