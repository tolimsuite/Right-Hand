package com.righthand.notification.service.notice;

import java.time.Instant;

public record NotificationNoticeSummaryView(
        long id,
        String title,
        String summary,
        String category,
        boolean pinned,
        int sortOrder,
        Instant publishedAt,
        long viewCount) {
}
