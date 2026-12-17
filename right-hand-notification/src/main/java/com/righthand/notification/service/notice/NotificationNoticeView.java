package com.righthand.notification.service.notice;

import java.time.Instant;

public record NotificationNoticeView(
        long id,
        String title,
        String summary,
        String content,
        String category,
        boolean pinned,
        int sortOrder,
        String status,
        Instant publishedAt,
        Instant startsAt,
        Instant endsAt,
        long viewCount,
        long createdBy,
        long updatedBy,
        Instant createdAt,
        Instant updatedAt) {
}
