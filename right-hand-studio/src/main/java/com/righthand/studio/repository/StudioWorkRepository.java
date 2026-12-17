package com.righthand.studio.repository;

import com.righthand.studio.entity.StudioWorkEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudioWorkRepository extends JpaRepository<StudioWorkEntity, Long> {
    Page<StudioWorkEntity> findByOwnerUserIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            long ownerUserId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select work from StudioWorkEntity work where work.id = :workId")
    Optional<StudioWorkEntity> findByIdForUpdate(@Param("workId") long workId);
}
