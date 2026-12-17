package com.righthand.asset.repository.custom;

import com.righthand.asset.entity.custom.AssetCustomEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetCustomRepository extends JpaRepository<AssetCustomEntity, Long> {
    Optional<AssetCustomEntity> findByIdAndDeletedAtIsNull(long id);

    @Query("select c from AssetCustomEntity c where c.ownerUserId = :ownerUserId and c.deletedAt is null"
            + " and (:assetType is null or c.assetType = :assetType)"
            + " and (:keyword is null or lower(c.assetName) like lower(concat('%', :keyword, '%'))"
            + " or lower(coalesce(c.personalityDesc, '')) like lower(concat('%', :keyword, '%')))"
            + " order by c.sortOrder desc, c.createdAt desc, c.id desc")
    Page<AssetCustomEntity> search(
            @Param("ownerUserId") long ownerUserId,
            @Param("assetType") String assetType,
            @Param("keyword") String keyword,
            Pageable pageable);
}
