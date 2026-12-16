package com.righthand.skill.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillInputRequestRepository extends JpaRepository<SkillInputRequestEntity, Long> {
    Optional<SkillInputRequestEntity> findFirstByRunIdAndStatusOrderByIdDesc(long runId, String status);
}
