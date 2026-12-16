package com.righthand.notification.service;

import java.time.Instant;

public record NotificationPreferenceView(String channel, boolean enabled, Instant updatedAt) {
}
