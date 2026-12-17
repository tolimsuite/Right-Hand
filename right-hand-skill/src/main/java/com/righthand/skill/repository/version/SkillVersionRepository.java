package com.righthand.skill.repository.version;

import com.righthand.skill.entity.version.SkillVersionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillVersionRepository extends JpaRepository<SkillVersionEntity, Long> {
    List<SkillVersionEntity> findBySkillIdOrderByCreatedAtDescIdDesc(long skillId);

    List<SkillVersionEntity> findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(long skillId);

    Page<SkillVersionEntity> findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(long skillId, Pageable pageable);

    Optional<SkillVersionEntity> findByIdAndSkillId(long id, long skillId);

    boolean existsBySkillIdAndVersion(long skillId, String version);

    boolean existsBySkillIdAndPackageDigest(long skillId, String packageDigest);
}
