package com.righthand.admin.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminOnboardingTourRepository extends JpaRepository<AdminOnboardingTourEntity, Long> {
    Optional<AdminOnboardingTourEntity> findByCode(String code);

    boolean existsByCode(String code);
}
