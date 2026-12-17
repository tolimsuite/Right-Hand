package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationPreferenceEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreferenceEntity, Long> {
    Optional<NotificationPreferenceEntity> findByUserIdAndChannel(long userId, String channel);

    List<NotificationPreferenceEntity> findByUserIdOrderByChannelAsc(long userId);
}
