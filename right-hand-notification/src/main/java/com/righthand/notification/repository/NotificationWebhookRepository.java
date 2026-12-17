package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationWebhookEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationWebhookRepository extends JpaRepository<NotificationWebhookEntity, Long> {
    Optional<NotificationWebhookEntity> findByUserIdAndUrl(long userId, String url);

    Page<NotificationWebhookEntity> findByUserIdOrderByCreatedAtDescIdDesc(long userId, Pageable pageable);

    List<NotificationWebhookEntity> findByUserIdAndEnabledTrueOrderByIdAsc(long userId);
}
