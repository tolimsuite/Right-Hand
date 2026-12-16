package com.righthand.compute.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SceneAssistantUserSettingRepository extends JpaRepository<SceneAssistantUserSettingEntity, Long> {
    Optional<SceneAssistantUserSettingEntity> findByUserId(long userId);
}
