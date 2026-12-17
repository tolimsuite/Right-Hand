package com.righthand.studio.service.work;

import com.righthand.studio.service.episode.StudioEpisodeView;
import java.time.Instant;
import java.util.List;

public record StudioWorkDetailView(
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
        Instant updatedAt,
        List<StudioEpisodeView> episodes) {
    public StudioWorkDetailView {
        episodes = List.copyOf(episodes);
    }
}
