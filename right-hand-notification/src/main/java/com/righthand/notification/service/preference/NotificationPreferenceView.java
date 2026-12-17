package com.righthand.notification.service.preference;

import java.time.Instant;

public record NotificationPreferenceView(String channel, boolean enabled, Instant updatedAt) {
}
