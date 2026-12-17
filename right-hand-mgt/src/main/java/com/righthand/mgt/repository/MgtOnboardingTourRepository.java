package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtOnboardingTourEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtOnboardingTourRepository extends JpaRepository<MgtOnboardingTourEntity, Long> {
    Optional<MgtOnboardingTourEntity> findByCode(String code);

    boolean existsByCode(String code);
}
