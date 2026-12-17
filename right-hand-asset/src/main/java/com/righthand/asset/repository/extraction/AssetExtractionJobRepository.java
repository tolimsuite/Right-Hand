package com.righthand.asset.repository.extraction;

import com.righthand.asset.entity.extraction.AssetExtractionJobEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetExtractionJobRepository extends JpaRepository<AssetExtractionJobEntity, Long> {
    Optional<AssetExtractionJobEntity> findByIdAndOwnerUserId(long id, long ownerUserId);

    @Query("select j from AssetExtractionJobEntity j where j.ownerUserId = :ownerUserId"
            + " and (:jobType is null or j.jobType = :jobType)"
            + " and (:status is null or j.status = :status)"
            + " order by j.createdAt desc, j.id desc")
    Page<AssetExtractionJobEntity> search(
            @Param("ownerUserId") long ownerUserId,
            @Param("jobType") String jobType,
            @Param("status") String status,
            Pageable pageable);
}
