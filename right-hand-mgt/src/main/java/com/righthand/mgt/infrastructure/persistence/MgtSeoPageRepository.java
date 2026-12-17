package com.righthand.mgt.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtSeoPageRepository extends JpaRepository<MgtSeoPageEntity, Long> {
    Optional<MgtSeoPageEntity> findByPath(String path);

    List<MgtSeoPageEntity> findByEnabledTrueOrderByPathAsc();

    boolean existsByPath(String path);
}
