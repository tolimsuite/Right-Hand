package com.righthand.realtime.service.outbox;

import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeLocalPublicationRegistry;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "right-hand.realtime",
        name = "cluster-polling-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RealtimeClusterBroadcaster {
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeClusterBroadcaster.class);
    private static final int BATCH_SIZE = 200;

    private final RealtimeHub realtimeHub;
    private final RealtimeSignalOutbox outbox;
    private final RealtimeLocalPublicationRegistry localPublications;
    private final Object pollMonitor = new Object();
    private long cursor = -1;

    public RealtimeClusterBroadcaster(
            RealtimeHub realtimeHub,
            RealtimeSignalOutbox outbox,
            RealtimeLocalPublicationRegistry localPublications,
            @Value("${right-hand.realtime.cluster-poll-ms:500}") long pollMs) {
        if (pollMs < 1) {
            throw new IllegalArgumentException(
                    "right-hand.realtime.cluster-poll-ms must be positive: " + pollMs);
        }
        this.realtimeHub = realtimeHub;
        this.outbox = outbox;
        this.localPublications = localPublications;
    }

    @PostConstruct
    public void initializeCursor() {
        synchronized (pollMonitor) {
            try {
                cursor = outbox.latestId();
            } catch (RuntimeException exception) {
                LOG.warn("Realtime cluster outbox cursor initialization failed", exception);
            }
        }
    }

    @Scheduled(fixedDelayString = "${right-hand.realtime.cluster-poll-ms:500}")
    public void scheduledPoll() {
        pollOnce();
    }

    public int pollOnce() {
        synchronized (pollMonitor) {
            if (cursor < 0) {
                try {
                    cursor = outbox.latestId();
                } catch (RuntimeException exception) {
                    LOG.warn("Realtime cluster outbox cursor initialization failed", exception);
                    return 0;
                }
            }
            int published = 0;
            try {
                while (true) {
                    RealtimeOutboxScan scan = localPublications.scan(outbox, cursor, BATCH_SIZE);
                    cursor = scan.highestScannedId();
                    for (RealtimeOutboxEntry entry : scan.remoteEntries()) {
                        try {
                            realtimeHub.publish(entry.signal());
                            published++;
                        } catch (RuntimeException exception) {
                            LOG.warn(
                                    "Realtime cluster signal delivery failed outboxId={} channel={} seq={}",
                                    entry.id(),
                                    entry.signal().channel(),
                                    entry.signal().seq(),
                                    exception);
                        }
                    }
                    if (scan.scannedCount() < BATCH_SIZE) {
                        break;
                    }
                }
            } catch (RuntimeException exception) {
                LOG.warn("Realtime cluster outbox poll failed cursor={}", cursor, exception);
            }
            return published;
        }
    }

    public long currentCursor() {
        synchronized (pollMonitor) {
            return cursor;
        }
    }
}
