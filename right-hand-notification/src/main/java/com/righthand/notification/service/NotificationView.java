package com.righthand.notification.service;

import java.time.Instant;

public record NotificationView(
        long id,
        String type,
        String title,
        String body,
        String resourceType,
        String resourceId,
        Instant readAt,
        Instant createdAt) {
}
