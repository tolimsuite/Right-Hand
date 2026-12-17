package com.righthand.notification.service.campaign;

import java.time.Instant;
import java.util.List;

public record NotificationCampaignDraft(
        String title,
        String content,
        String recipientType,
        List<Long> recipientUserIds,
        Instant scheduledAt) {
    public NotificationCampaignDraft {
        recipientUserIds = recipientUserIds == null ? List.of() : List.copyOf(recipientUserIds);
    }
}
