package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtDictTypeEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtDictTypeRepository extends JpaRepository<MgtDictTypeEntity, Long> {
    Optional<MgtDictTypeEntity> findByCode(String code);

    boolean existsByCode(String code);

    Page<MgtDictTypeEntity> findByNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
            String name, String code, Pageable pageable);
}
