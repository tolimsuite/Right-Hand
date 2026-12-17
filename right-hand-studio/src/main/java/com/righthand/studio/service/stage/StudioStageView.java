package com.righthand.studio.service.stage;

import java.time.Instant;

public record StudioStageView(String stage, String contentJson, long revision, Instant updatedAt) {
}
