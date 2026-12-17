package com.righthand.skill.repository.run;

import com.righthand.skill.entity.run.SkillInputRequestEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillInputRequestRepository extends JpaRepository<SkillInputRequestEntity, Long> {
    Optional<SkillInputRequestEntity> findFirstByRunIdAndStatusOrderByIdDesc(long runId, String status);
}
