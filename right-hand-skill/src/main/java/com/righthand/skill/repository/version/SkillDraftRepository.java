package com.righthand.skill.repository.version;

import com.righthand.skill.entity.version.SkillDraftEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillDraftRepository extends JpaRepository<SkillDraftEntity, Long> {
    Optional<SkillDraftEntity> findBySkillIdAndOwnerUserId(long skillId, long ownerUserId);

    boolean existsBySkillIdAndOwnerUserId(long skillId, long ownerUserId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select draft from SkillDraftEntity draft where draft.id = :id")
    Optional<SkillDraftEntity> findByIdForUpdate(@Param("id") long id);
}
