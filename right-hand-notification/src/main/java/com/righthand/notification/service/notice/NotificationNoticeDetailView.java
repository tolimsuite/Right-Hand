package com.righthand.notification.service.notice;

import java.time.Instant;

public record NotificationNoticeDetailView(
        long id,
        String title,
        String summary,
        String content,
        String category,
        boolean pinned,
        int sortOrder,
        Instant publishedAt,
        Instant startsAt,
        Instant endsAt,
        long viewCount) {
}
