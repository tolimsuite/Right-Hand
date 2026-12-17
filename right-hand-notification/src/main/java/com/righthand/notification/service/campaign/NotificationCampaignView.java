package com.righthand.notification.service.campaign;

import java.time.Instant;
import java.util.List;

public record NotificationCampaignView(
        long id,
        String title,
        String content,
        String recipientType,
        String status,
        long recipientCount,
        List<Long> recipientUserIds,
        Instant scheduledAt,
        Instant publishedAt,
        Instant withdrawnAt,
        long createdBy,
        long updatedBy,
        Instant createdAt,
        Instant updatedAt,
        long version) {
    public NotificationCampaignView {
        recipientUserIds = List.copyOf(recipientUserIds);
    }
}
