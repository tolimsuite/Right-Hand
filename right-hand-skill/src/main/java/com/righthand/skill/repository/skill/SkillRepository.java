package com.righthand.skill.repository.skill;

import com.righthand.skill.entity.skill.SkillEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillRepository extends JpaRepository<SkillEntity, Long>, JpaSpecificationExecutor<SkillEntity> {
    boolean existsByCode(String code);

    org.springframework.data.domain.Page<SkillEntity> findAllByOrderByIdDesc(org.springframework.data.domain.Pageable pageable);

    Optional<SkillEntity> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select skill from SkillEntity skill where skill.id = :id")
    Optional<SkillEntity> findByIdForUpdate(@Param("id") long id);
}
