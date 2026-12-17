package com.righthand.model.repository.library;

import com.righthand.model.entity.library.ModelLibraryUsageEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ModelLibraryUsageRepository extends JpaRepository<ModelLibraryUsageEntity, Long> {
    boolean existsByItemIdAndUserIdAndOperationId(Long itemId, Long userId, String operationId);
    boolean existsByItemIdAndUserIdAndWorkspaceId(Long itemId, Long userId, Long workspaceId);
    long countByItemId(Long itemId);
}
