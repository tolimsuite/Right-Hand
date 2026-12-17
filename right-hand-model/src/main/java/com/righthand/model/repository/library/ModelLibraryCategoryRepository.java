package com.righthand.model.repository.library;

import com.righthand.model.entity.library.ModelLibraryCategoryEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelLibraryCategoryRepository extends JpaRepository<ModelLibraryCategoryEntity, Long> {
    List<ModelLibraryCategoryEntity> findAllByOrderBySortOrderAscIdAsc();
    Page<ModelLibraryCategoryEntity> findAllByOrderBySortOrderAscIdAsc(Pageable pageable);
    Page<ModelLibraryCategoryEntity> findByStatusOrderBySortOrderAscIdAsc(String status, Pageable pageable);
}
