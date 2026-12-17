package com.righthand.model.repository.library;

import com.righthand.model.entity.library.ModelLibraryItemEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelLibraryItemRepository extends JpaRepository<ModelLibraryItemEntity, Long>, JpaSpecificationExecutor<ModelLibraryItemEntity> {
    boolean existsByModelIdAndVersionNo(String modelId, Integer versionNo);
    Optional<ModelLibraryItemEntity> findByModelIdAndVersionNo(String modelId, Integer versionNo);
    long countByCategoryId(Long categoryId);
    List<ModelLibraryItemEntity> findByIdIn(Collection<Long> ids);

    List<ModelLibraryItemEntity> findByModelIdOrderByVersionNoDesc(String modelId);
}
