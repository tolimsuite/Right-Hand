package com.righthand.asset.repository.cleanup;

import com.righthand.asset.entity.cleanup.AssetCleanupCursorEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssetCleanupCursorRepository extends JpaRepository<AssetCleanupCursorEntity, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AssetCleanupCursorEntity c where c.cursorName = :cursorName")
    Optional<AssetCleanupCursorEntity> findByCursorNameForUpdate(@Param("cursorName") String cursorName);
}
