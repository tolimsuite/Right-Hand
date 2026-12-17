package com.righthand.runtime.repository;

import com.righthand.runtime.entity.RuntimeModelRetirementEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeModelRetirementRepository
        extends JpaRepository<RuntimeModelRetirementEntity, Long> {
    Optional<RuntimeModelRetirementEntity> findByModelCode(String modelCode);

    boolean existsByModelCode(String modelCode);
}
