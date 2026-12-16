package com.righthand.canvas.service;

import java.util.List;

public record ChangeFeed(List<OperationResult> items, long lastEventSeq, boolean hasMore) {
    public ChangeFeed {
        items = List.copyOf(items);
    }
}
