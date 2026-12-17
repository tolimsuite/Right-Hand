package com.righthand.studio.service.event;

import java.util.List;

public record StudioGenerationJobEventPage(
        List<StudioGenerationJobEventView> items, boolean hasMore) {
    public StudioGenerationJobEventPage {
        items = List.copyOf(items);
    }
}
