package com.righthand.notification.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationNoticeRepository extends JpaRepository<NotificationNoticeEntity, Long> {
}
