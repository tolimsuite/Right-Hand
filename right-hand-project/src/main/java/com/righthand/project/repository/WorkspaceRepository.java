package com.righthand.project.repository;

import com.righthand.project.entity.WorkspaceEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkspaceRepository extends JpaRepository<WorkspaceEntity, Long> {
    Optional<WorkspaceEntity> findByProjectId(long projectId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select workspace from WorkspaceEntity workspace where workspace.id = :id")
    Optional<WorkspaceEntity> findByIdForUpdate(@Param("id") long id);
}
