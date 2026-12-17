package com.righthand.assistant.service.stream;

import java.util.List;

public record AssistantStreamDeltaFeed(List<AssistantStreamDeltaView> items, boolean hasMore) {
    public AssistantStreamDeltaFeed {
        items = List.copyOf(items);
    }
}
