package com.righthand.compute.repository;

import com.righthand.compute.entity.SceneAssistantUserSettingEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SceneAssistantUserSettingRepository extends JpaRepository<SceneAssistantUserSettingEntity, Long> {
    Optional<SceneAssistantUserSettingEntity> findByUserId(long userId);
}
