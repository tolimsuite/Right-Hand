package com.righthand.skill.repository.resource;

import com.righthand.skill.entity.resource.SkillResourceEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillResourceRepository extends JpaRepository<SkillResourceEntity, Long> {
    Page<SkillResourceEntity> findBySkillVersionIdOrderByPathAscIdAsc(long skillVersionId, Pageable pageable);

    List<SkillResourceEntity> findBySkillVersionIdOrderByPathAscIdAsc(long skillVersionId);

    Optional<SkillResourceEntity> findByIdAndSkillVersionId(long id, long skillVersionId);

    boolean existsBySkillVersionIdAndPath(long skillVersionId, String path);
}
