package com.righthand.mgt.repository;

import com.righthand.mgt.entity.MgtFaqEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtFaqRepository extends JpaRepository<MgtFaqEntity, Long> {
    List<MgtFaqEntity> findAllByOrderBySortOrderAscIdAsc();

    List<MgtFaqEntity> findByEnabledTrueOrderBySortOrderAscIdAsc();
}
