package com.righthand.canvas.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CanvasOperationRepository extends JpaRepository<CanvasOperationEntity, Long> {
    Optional<CanvasOperationEntity> findByWorkspaceIdAndOperationId(long workspaceId, String operationId);

    List<CanvasOperationEntity> findByWorkspaceIdAndEventSeqGreaterThanOrderByEventSeqAsc(
            long workspaceId, long eventSeq, Pageable pageable);
}
