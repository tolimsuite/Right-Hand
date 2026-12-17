package com.righthand.generation.service.event;

import java.util.List;

public record GenerationEventFeed(List<GenerationEventView> items, long lastSeq, boolean hasMore) {
    public GenerationEventFeed {
        items = List.copyOf(items);
    }
}
