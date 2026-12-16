package com.righthand.runtime.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RuntimeModelRetirementRepository
        extends JpaRepository<RuntimeModelRetirementEntity, Long> {
    Optional<RuntimeModelRetirementEntity> findByModelCode(String modelCode);

    boolean existsByModelCode(String modelCode);
}
