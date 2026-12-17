package com.righthand.realtime.service.events;

import java.util.List;

public record UserEventFeed(List<UserEventView> items, boolean hasMore) {
    public UserEventFeed {
        items = List.copyOf(items);
    }
}
