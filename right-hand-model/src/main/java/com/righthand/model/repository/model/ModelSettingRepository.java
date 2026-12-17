package com.righthand.model.repository.model;

import com.righthand.model.entity.model.ModelSettingEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelSettingRepository extends JpaRepository<ModelSettingEntity, Long> {
    Optional<ModelSettingEntity> findBySettingKey(String settingKey);
}
