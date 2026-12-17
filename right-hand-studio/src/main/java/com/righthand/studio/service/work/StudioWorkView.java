package com.righthand.studio.service.work;

import java.time.Instant;

public record StudioWorkView(
        long id,
        String title,
        String description,
        String genre,
        String style,
        String aspectRatio,
        String scriptType,
        String creationMode,
        String status,
        String currentStep,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
