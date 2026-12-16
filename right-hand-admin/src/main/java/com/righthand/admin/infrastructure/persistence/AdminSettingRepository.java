package com.righthand.admin.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminSettingRepository extends JpaRepository<AdminSettingEntity, Long> {
    Optional<AdminSettingEntity> findBySettingKey(String settingKey);

    Page<AdminSettingEntity> findBySettingKeyContainingIgnoreCaseOrDescriptionContainingIgnoreCase(
            String settingKey, String description, Pageable pageable);
}
