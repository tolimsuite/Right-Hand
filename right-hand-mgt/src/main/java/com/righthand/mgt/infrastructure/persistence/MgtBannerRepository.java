package com.righthand.mgt.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MgtBannerRepository extends JpaRepository<MgtBannerEntity, Long> {
    List<MgtBannerEntity> findAllByOrderBySortOrderAscIdAsc();

    List<MgtBannerEntity> findByEnabledTrueOrderBySortOrderAscIdAsc();
}
