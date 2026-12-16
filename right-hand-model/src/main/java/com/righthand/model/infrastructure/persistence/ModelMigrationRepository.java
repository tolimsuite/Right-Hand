package com.righthand.model.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelMigrationRepository extends JpaRepository<ModelMigrationEntity, Long> {
    Optional<ModelMigrationEntity> findByRequestKey(String requestKey);
    Page<ModelMigrationEntity> findAllByOrderByIdDesc(Pageable pageable);
}
