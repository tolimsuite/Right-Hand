package com.righthand.notification.service.notification;

public record CreateNotificationCommand(
        long userId,
        String type,
        String title,
        String body,
        String resourceType,
        String resourceId,
        String dedupeKey) {
}
