package com.righthand.asset.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetStorageConfigRepository extends JpaRepository<AssetStorageConfigEntity, Long> {
}
