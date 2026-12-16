package com.righthand.notification.service;

import java.time.Instant;

public record NotificationWebhookView(
        long id,
        String url,
        boolean enabled,
        Instant createdAt) {
}
