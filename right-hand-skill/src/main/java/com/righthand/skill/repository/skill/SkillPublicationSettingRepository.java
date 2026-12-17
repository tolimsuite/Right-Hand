package com.righthand.skill.repository.skill;

import com.righthand.skill.entity.skill.SkillPublicationSettingEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillPublicationSettingRepository extends JpaRepository<SkillPublicationSettingEntity, Long> {
    Optional<SkillPublicationSettingEntity> findFirstByOrderByIdAsc();
}
