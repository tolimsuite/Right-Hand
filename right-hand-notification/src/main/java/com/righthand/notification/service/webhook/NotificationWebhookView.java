package com.righthand.notification.service.webhook;

import java.time.Instant;

public record NotificationWebhookView(
        long id,
        String url,
        boolean enabled,
        Instant createdAt) {
}
