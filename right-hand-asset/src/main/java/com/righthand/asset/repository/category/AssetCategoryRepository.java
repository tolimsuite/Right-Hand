package com.righthand.asset.repository.category;

import com.righthand.asset.entity.category.AssetCategoryEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetCategoryRepository extends JpaRepository<AssetCategoryEntity, Long> {
    List<AssetCategoryEntity> findByCategoryTypeAndOwnerUserIdInOrderBySortOrderAscIdAsc(
            String categoryType, Collection<Long> ownerUserIds);

    List<AssetCategoryEntity> findByOwnerUserIdInOrderBySortOrderAscIdAsc(Collection<Long> ownerUserIds);

    Page<AssetCategoryEntity> findByCategoryTypeAndOwnerUserIdInOrderBySortOrderAscIdAsc(
            String categoryType, Collection<Long> ownerUserIds, Pageable pageable);

    @Query("select c from AssetCategoryEntity c"
            + " where (:categoryType is null or c.categoryType = :categoryType) and c.ownerUserId in :ownerUserIds"
            + " and (:parentId is null or c.parentId = :parentId)"
            + " and (:keyword is null or lower(c.name) like lower(concat('%', :keyword, '%'))"
            + " or lower(c.code) like lower(concat('%', :keyword, '%')))"
            + " order by c.sortOrder asc, c.id asc")
    Page<AssetCategoryEntity> search(
            @Param("categoryType") String categoryType,
            @Param("ownerUserIds") Collection<Long> ownerUserIds,
            @Param("parentId") Long parentId,
            @Param("keyword") String keyword,
            Pageable pageable);

    Optional<AssetCategoryEntity> findByOwnerUserIdAndCategoryTypeAndCode(
            long ownerUserId, String categoryType, String code);

    Optional<AssetCategoryEntity> findByOwnerUserIdAndCategoryTypeAndCodeAndIdNot(
            long ownerUserId, String categoryType, String code, long id);

    long countByParentId(long parentId);
}
