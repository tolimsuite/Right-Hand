package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationEntity, Long> {
    Optional<NotificationEntity> findByUserIdAndDedupeKey(long userId, String dedupeKey);

    Page<NotificationEntity> findByUserIdOrderByCreatedAtDescIdDesc(long userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(long userId);

    @Modifying
    @Query("update NotificationEntity notification set notification.readAt = :now"
            + " where notification.userId = :userId and notification.readAt is null")
    int markAllReadByUserId(@Param("userId") long userId, @Param("now") Instant now);

    @Query("select notification.id from NotificationEntity notification"
            + " where notification.dedupeKey like concat(:prefix, '%')")
    List<Long> findIdsByDedupeKeyPrefix(@Param("prefix") String prefix);

    @Modifying
    @Query("delete from NotificationEntity notification where notification.id in :ids")
    int deleteByIdIn(@Param("ids") Collection<Long> ids);
}
