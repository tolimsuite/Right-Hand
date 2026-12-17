package com.righthand.notification.repository;

import com.righthand.notification.entity.NotificationNoticeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationNoticeRepository extends JpaRepository<NotificationNoticeEntity, Long> {
}
