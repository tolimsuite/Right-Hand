package com.righthand.assistant.service;

import java.util.List;

public record AssistantMessageFeed(List<AssistantMessageView> items, long lastSeq, boolean hasMore) {
    public AssistantMessageFeed {
        items = List.copyOf(items);
    }
}
