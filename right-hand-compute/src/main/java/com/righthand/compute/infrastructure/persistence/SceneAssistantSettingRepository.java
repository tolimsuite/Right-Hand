package com.righthand.compute.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SceneAssistantSettingRepository extends JpaRepository<SceneAssistantSettingEntity, Long> {
    Optional<SceneAssistantSettingEntity> findBySettingScope(String settingScope);
}
