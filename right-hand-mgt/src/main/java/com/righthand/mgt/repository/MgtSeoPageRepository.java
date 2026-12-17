package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtSeoPageEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtSeoPageRepository extends JpaRepository<MgtSeoPageEntity, Long> {
    Optional<MgtSeoPageEntity> findByPath(String path);

    List<MgtSeoPageEntity> findByEnabledTrueOrderByPathAsc();

    boolean existsByPath(String path);
}
