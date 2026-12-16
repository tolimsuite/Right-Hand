package com.righthand.admin.infrastructure.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminBannerRepository extends JpaRepository<AdminBannerEntity, Long> {
    List<AdminBannerEntity> findAllByOrderBySortOrderAscIdAsc();

    List<AdminBannerEntity> findByEnabledTrueOrderBySortOrderAscIdAsc();
}
