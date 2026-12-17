package com.righthand.canvas.repository;

import com.righthand.canvas.entity.CanvasObjectEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CanvasObjectRepository extends JpaRepository<CanvasObjectEntity, Long> {
    List<CanvasObjectEntity> findByWorkspaceIdAndDeletedFalseOrderByIdAsc(long workspaceId);

    Optional<CanvasObjectEntity> findByWorkspaceIdAndObjectId(long workspaceId, String objectId);
}
