package com.righthand.notification.service;

public record CreateNotificationCommand(
        long userId,
        String type,
        String title,
        String body,
        String resourceType,
        String resourceId,
        String dedupeKey) {
}
