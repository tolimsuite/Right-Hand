package com.righthand.studio.service;

import java.time.Instant;

public record StudioStageSummaryView(String stage, long revision, Instant updatedAt) {
}
