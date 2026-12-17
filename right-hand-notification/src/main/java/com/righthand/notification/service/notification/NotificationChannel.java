package com.righthand.notification.service.notification;

import com.righthand.support.error.ValidationException;
import java.util.Locale;

public enum NotificationChannel {
    IN_APP(true),
    EMAIL(false),
    WEBHOOK(true);

    private final boolean defaultEnabled;

    NotificationChannel(boolean defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
    }

    public boolean defaultEnabled() {
        return defaultEnabled;
    }

    public static NotificationChannel parse(String value) {
        if (value == null) {
            throw invalidChannel();
        }
        try {
            return NotificationChannel.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalidChannel();
        }
    }

    private static ValidationException invalidChannel() {
        return new ValidationException(
                "INVALID_NOTIFICATION_CHANNEL",
                "Notification channel must be one of IN_APP, EMAIL, WEBHOOK.");
    }
}
