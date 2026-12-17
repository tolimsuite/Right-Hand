package com.righthand.realtime.service.outbox;

import com.righthand.realtime.service.hub.RealtimeSignal;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalLong;

public final class InMemoryRealtimeOutbox implements RealtimeSignalOutbox {
    private final List<RealtimeOutboxEntry> entries = new ArrayList<>();
    private long nextId = 1;
    private boolean failReads;

    long add(String channel, long seq) {
        long id = nextId++;
        entries.add(new RealtimeOutboxEntry(id, new RealtimeSignal(channel, seq)));
        return id;
    }

    void failReads(boolean failReads) {
        this.failReads = failReads;
    }

    @Override
    public OptionalLong append(String channel, long seq) {
        return OptionalLong.of(add(channel, seq));
    }

    @Override
    public long latestId() {
        return entries.isEmpty() ? 0 : entries.getLast().id();
    }

    @Override
    public List<RealtimeOutboxEntry> readAfter(long afterId, int limit) {
        if (failReads) {
            throw new IllegalStateException("outbox read failed");
        }
        return entries.stream()
                .filter(entry -> entry.id() > afterId)
                .limit(limit)
                .toList();
    }

    @Override
    public List<RealtimeSignal> readHistory(String channel, long afterSeq, int limit) {
        List<RealtimeSignal> matches = entries.stream()
                .map(RealtimeOutboxEntry::signal)
                .filter(signal -> signal.channel().equals(channel) && signal.seq() > afterSeq)
                .toList();
        return matches.size() <= limit ? matches : matches.subList(matches.size() - limit, matches.size());
    }
}
