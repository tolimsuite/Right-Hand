package com.righthand.asset.repository.storage;

import com.righthand.asset.entity.storage.AssetStorageConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetStorageConfigRepository extends JpaRepository<AssetStorageConfigEntity, Long> {
}
