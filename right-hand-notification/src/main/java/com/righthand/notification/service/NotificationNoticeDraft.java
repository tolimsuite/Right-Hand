package com.righthand.notification.service;

import java.time.Instant;

public record NotificationNoticeDraft(
        String title,
        String summary,
        String content,
        String category,
        Boolean pinned,
        Integer sortOrder,
        String status,
        Instant startsAt,
        Instant endsAt) {
}
