package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationDeliveryEntity;
import com.righthand.notification.entity.NotificationEntity;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDeliveryEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select delivery from NotificationDeliveryEntity delivery where delivery.id = :id")
    Optional<NotificationDeliveryEntity> findByIdForUpdate(@Param("id") long id);

    @Query("select delivery.id from NotificationDeliveryEntity delivery"
            + " where delivery.status = :status and delivery.nextAttemptAt <= :now"
            + " and (delivery.leaseOwner is null or delivery.leasedUntil is null"
            + " or delivery.leasedUntil <= :now)"
            + " order by delivery.id asc")
    List<Long> findClaimableIds(
            @Param("status") String status, @Param("now") Instant now, Pageable pageable);

    @Query(value = "select delivery from NotificationDeliveryEntity delivery"
            + " join NotificationEntity notification on notification.id = delivery.notificationId"
            + " where notification.userId = :userId"
            + " order by delivery.createdAt desc, delivery.id desc",
            countQuery = "select count(delivery) from NotificationDeliveryEntity delivery"
                    + " join NotificationEntity notification on notification.id = delivery.notificationId"
                    + " where notification.userId = :userId")
    Page<NotificationDeliveryEntity> findPageByNotificationUserId(
            @Param("userId") long userId, Pageable pageable);

    @Query(value = "select delivery from NotificationDeliveryEntity delivery"
            + " join NotificationEntity notification on notification.id = delivery.notificationId"
            + " where notification.userId = :userId and delivery.status = :status"
            + " order by delivery.createdAt desc, delivery.id desc",
            countQuery = "select count(delivery) from NotificationDeliveryEntity delivery"
                    + " join NotificationEntity notification on notification.id = delivery.notificationId"
                    + " where notification.userId = :userId and delivery.status = :status")
    Page<NotificationDeliveryEntity> findPageByNotificationUserIdAndStatus(
            @Param("userId") long userId, @Param("status") String status, Pageable pageable);

    List<NotificationDeliveryEntity> findByWebhookIdAndStatus(long webhookId, String status);

    @Modifying
    @Query("delete from NotificationDeliveryEntity delivery where delivery.notificationId in :notificationIds")
    int deleteByNotificationIdIn(@Param("notificationIds") Collection<Long> notificationIds);
}
