package com.righthand.admin.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminSeoPageRepository extends JpaRepository<AdminSeoPageEntity, Long> {
    Optional<AdminSeoPageEntity> findByPath(String path);

    List<AdminSeoPageEntity> findByEnabledTrueOrderByPathAsc();

    boolean existsByPath(String path);
}
