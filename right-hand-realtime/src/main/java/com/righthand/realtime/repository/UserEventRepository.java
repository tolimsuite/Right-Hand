package com.righthand.realtime.repository;

import com.righthand.realtime.entity.UserEventEntity;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserEventRepository extends JpaRepository<UserEventEntity, Long> {
    Page<UserEventEntity> findByUserIdOrderBySeqDesc(long userId, Pageable pageable);

    Page<UserEventEntity> findByUserIdAndEventTypeOrderBySeqDesc(
            long userId, String eventType, Pageable pageable);

    Page<UserEventEntity> findByUserIdAndReadAtIsNullOrderBySeqDesc(
            long userId, Pageable pageable);

    Page<UserEventEntity> findByUserIdAndEventTypeAndReadAtIsNullOrderBySeqDesc(
            long userId, String eventType, Pageable pageable);

    long countByUserIdAndReadAtIsNull(long userId);

    List<UserEventEntity> findByUserIdAndSeqGreaterThanOrderBySeqAsc(
            long userId, long afterSeq, Pageable pageable);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserEventEntity userEvent set userEvent.readAt = :readAt"
            + " where userEvent.userId = :userId and userEvent.readAt is null")
    int markAllRead(@Param("userId") long userId, @Param("readAt") Instant readAt);
}
