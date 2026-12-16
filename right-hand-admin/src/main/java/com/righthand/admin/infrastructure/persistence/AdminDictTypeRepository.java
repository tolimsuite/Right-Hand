package com.righthand.admin.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminDictTypeRepository extends JpaRepository<AdminDictTypeEntity, Long> {
    Optional<AdminDictTypeEntity> findByCode(String code);

    boolean existsByCode(String code);

    Page<AdminDictTypeEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
            String name, String code, Pageable pageable);
}
