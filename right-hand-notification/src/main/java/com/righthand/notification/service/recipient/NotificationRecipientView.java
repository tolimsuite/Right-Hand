package com.righthand.notification.service.recipient;

public record NotificationRecipientView(
        long id,
        String username,
        String email,
        String avatarUrl,
        String status) {
}
