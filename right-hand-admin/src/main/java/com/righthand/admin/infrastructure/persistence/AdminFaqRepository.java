package com.righthand.admin.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminFaqRepository extends JpaRepository<AdminFaqEntity, Long> {
    List<AdminFaqEntity> findAllByOrderBySortOrderAscIdAsc();

    List<AdminFaqEntity> findByEnabledTrueOrderBySortOrderAscIdAsc();
}
