package com.righthand.asset.repository.asset;

import com.righthand.asset.entity.asset.AssetEntity;
import com.righthand.asset.entity.asset.AssetTagEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetRepository extends JpaRepository<AssetEntity, Long> {
    Page<AssetEntity> findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
            long ownerUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AssetEntity a where a.id = :assetId")
    Optional<AssetEntity> findByIdForUpdate(@Param("assetId") long assetId);

    @Query("select a.id from AssetEntity a"
            + " where a.deletedAt is not null and a.deletedAt < :cutoff"
            + " and a.contentPurgedAt is null and a.id > :afterId"
            + " order by a.id asc")
    List<Long> findDeletedAssetIdsForPurge(
            @Param("afterId") long afterId,
            @Param("cutoff") Instant cutoff,
            Pageable pageable);

    @Query("select a.storageKey from AssetEntity a where a.storageKey is not null")
    List<String> findAllStorageKeys();

    @Query("select a from AssetEntity a where a.ownerUserId = :ownerUserId and a.deletedAt is null"
            + " and (:kind is null or a.kind = :kind)"
            + " and (:categoryId is null or a.categoryId = :categoryId)"
            + " and (:keyword is null or lower(coalesce(a.originalFileName, '')) like lower(concat('%', :keyword, '%'))"
            + " or lower(coalesce(a.description, '')) like lower(concat('%', :keyword, '%')))"
            + " and (:tag is null or exists (select t.id from AssetTagEntity t"
            + " where t.assetId = a.id and t.tag = :tag))"
            + " order by a.createdAt desc, a.id desc")
    Page<AssetEntity> searchOwned(
            @Param("ownerUserId") long ownerUserId,
            @Param("kind") String kind,
            @Param("categoryId") Long categoryId,
            @Param("keyword") String keyword,
            @Param("tag") String tag,
            Pageable pageable);

    long countByCategoryIdAndDeletedAtIsNull(long categoryId);

    long countByCategoryId(long categoryId);

    long countByCategoryIdAndOwnerUserIdAndDeletedAtIsNull(long categoryId, long ownerUserId);

    long countByOwnerUserIdAndDeletedAtIsNull(long ownerUserId);
}
