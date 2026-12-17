package com.righthand.studio.service.episode;

import java.time.Instant;

public record StudioEpisodeView(
        long id,
        long workId,
        int episodeNo,
        String title,
        String currentStep,
        String status,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
