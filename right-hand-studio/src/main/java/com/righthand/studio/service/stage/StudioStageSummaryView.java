package com.righthand.studio.service.stage;

import java.time.Instant;

public record StudioStageSummaryView(String stage, long revision, Instant updatedAt) {
}
