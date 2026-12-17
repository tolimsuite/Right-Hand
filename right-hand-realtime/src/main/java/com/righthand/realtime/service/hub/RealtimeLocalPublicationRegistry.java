package com.righthand.realtime.service.hub;

import com.righthand.realtime.service.outbox.RealtimeOutboxEntry;
import com.righthand.realtime.service.outbox.RealtimeOutboxScan;
import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import java.util.ArrayList;
import java.util.List;
import java.util.NavigableSet;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentSkipListSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RealtimeLocalPublicationRegistry {
    private final boolean trackingEnabled;
    private final NavigableSet<Long> locallyPublishedIds = new ConcurrentSkipListSet<>();
    private final Object monitor = new Object();

    public RealtimeLocalPublicationRegistry(
            @Value("${right-hand.realtime.cluster-polling-enabled:true}") boolean trackingEnabled) {
        this.trackingEnabled = trackingEnabled;
    }

    public OptionalLong appendLocal(RealtimeSignalOutbox outbox, RealtimeSignal signal) {
        synchronized (monitor) {
            OptionalLong id = outbox.append(signal.channel(), signal.seq());
            if (trackingEnabled && id.isPresent()) {
                locallyPublishedIds.add(id.getAsLong());
            }
            return id;
        }
    }

    public RealtimeOutboxScan scan(RealtimeSignalOutbox outbox, long afterId, int limit) {
        synchronized (monitor) {
            List<RealtimeOutboxEntry> entries = outbox.readAfter(afterId, limit);
            if (entries.isEmpty()) {
                return new RealtimeOutboxScan(List.of(), afterId, 0);
            }
            List<RealtimeOutboxEntry> remoteEntries = new ArrayList<>();
            for (RealtimeOutboxEntry entry : entries) {
                if (!trackingEnabled || !locallyPublishedIds.contains(entry.id())) {
                    remoteEntries.add(entry);
                }
            }
            long highestScannedId = entries.getLast().id();
            if (trackingEnabled) {
                locallyPublishedIds.headSet(highestScannedId, true).clear();
            }
            return new RealtimeOutboxScan(remoteEntries, highestScannedId, entries.size());
        }
    }

    public int trackedCount() {
        synchronized (monitor) {
            return locallyPublishedIds.size();
        }
    }
}
