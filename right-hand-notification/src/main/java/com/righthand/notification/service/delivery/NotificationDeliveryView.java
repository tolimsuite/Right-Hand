package com.righthand.notification.service.delivery;

import java.time.Instant;

public record NotificationDeliveryView(
        long id,
        long notificationId,
        long webhookId,
        String status,
        int attempts,
        Instant nextAttemptAt,
        String lastError,
        Instant createdAt,
        Instant updatedAt) {
}
