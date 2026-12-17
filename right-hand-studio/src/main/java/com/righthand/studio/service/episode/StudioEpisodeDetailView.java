package com.righthand.studio.service.episode;

import com.righthand.studio.service.stage.StudioStageSummaryView;
import java.time.Instant;
import java.util.List;

public record StudioEpisodeDetailView(
        long id,
        long workId,
        int episodeNo,
        String title,
        String currentStep,
        String status,
        long version,
        Instant createdAt,
        Instant updatedAt,
        List<StudioStageSummaryView> stages) {
    public StudioEpisodeDetailView {
        stages = List.copyOf(stages);
    }
}
