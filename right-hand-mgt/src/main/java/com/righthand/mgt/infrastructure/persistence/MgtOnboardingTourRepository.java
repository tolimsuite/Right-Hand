package com.righthand.mgt.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtOnboardingTourRepository extends JpaRepository<MgtOnboardingTourEntity, Long> {
    Optional<MgtOnboardingTourEntity> findByCode(String code);

    boolean existsByCode(String code);
}
