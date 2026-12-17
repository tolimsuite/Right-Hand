package com.righthand.realtime.service.outbox;

import com.righthand.realtime.service.hub.RealtimeSignal;
import java.util.List;
import java.util.OptionalLong;

public interface RealtimeSignalOutbox {
    OptionalLong append(String channel, long seq);

    long latestId();

    List<RealtimeOutboxEntry> readAfter(long afterId, int limit);

    List<RealtimeSignal> readHistory(String channel, long afterSeq, int limit);
}
