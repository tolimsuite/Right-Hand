package com.righthand.asset.repository.asset;

import com.righthand.asset.entity.asset.AssetTagEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetTagRepository extends JpaRepository<AssetTagEntity, Long> {
    List<AssetTagEntity> findByAssetIdOrderByTagAsc(long assetId);

    List<AssetTagEntity> findByAssetIdInOrderByAssetIdAscTagAsc(Collection<Long> assetIds);

    void deleteByAssetId(long assetId);
}
