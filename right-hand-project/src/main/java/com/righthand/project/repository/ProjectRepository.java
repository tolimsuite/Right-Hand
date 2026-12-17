package com.righthand.project.repository;

import com.righthand.project.entity.ProjectEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<ProjectEntity, Long> {
    Page<ProjectEntity> findByOwnerUserIdOrderByIdDesc(long ownerUserId, Pageable pageable);
}
