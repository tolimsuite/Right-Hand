package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtSettingEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtSettingRepository extends JpaRepository<MgtSettingEntity, Long> {
    Optional<MgtSettingEntity> findBySettingKey(String settingKey);

    Page<MgtSettingEntity> findBySettingKeyContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
            String settingKey, String description, Pageable pageable);
}
