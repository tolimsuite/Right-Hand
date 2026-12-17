package com.righthand.realtime.service.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.righthand.realtime.service.hub.RealtimeHub;
import com.righthand.realtime.service.hub.RealtimeLocalPublicationRegistry;
import com.righthand.realtime.service.hub.RealtimeSignal;
import com.righthand.realtime.service.hub.RealtimeSubscription;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class RealtimeClusterBroadcasterTest {
    @Test
    void startsAtSnapshotThenBroadcastsRowsAppendedAfterStartupExactlyOnce() {
        InMemoryRealtimeOutbox outbox = new InMemoryRealtimeOutbox();
        outbox.add("workspace:1", 1);
        RealtimeHub hub = new RealtimeHub();
        RealtimeClusterBroadcaster broadcaster = new RealtimeClusterBroadcaster(
                hub, outbox, new RealtimeLocalPublicationRegistry(true), 500);
        broadcaster.initializeCursor();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:1", received::add);
        try {
            assertThat(broadcaster.pollOnce()).isZero();
            assertThat(received).isEmpty();
            assertThat(broadcaster.currentCursor()).isEqualTo(1);

            outbox.add("workspace:1", 2);
            outbox.add("workspace:2", 1);

            assertThat(broadcaster.pollOnce()).isEqualTo(2);
            assertThat(received).containsExactly(new RealtimeSignal("workspace:1", 2));
            assertThat(broadcaster.currentCursor()).isEqualTo(3);

            assertThat(broadcaster.pollOnce()).isZero();
            assertThat(received).containsExactly(new RealtimeSignal("workspace:1", 2));
        } finally {
            subscription.close();
        }
    }

    @Test
    void skipsRowsPublishedLocallyButStillAdvancesCursor() {
        InMemoryRealtimeOutbox outbox = new InMemoryRealtimeOutbox();
        RealtimeHub hub = new RealtimeHub();
        RealtimeLocalPublicationRegistry registry = new RealtimeLocalPublicationRegistry(true);
        RealtimeClusterBroadcaster broadcaster = new RealtimeClusterBroadcaster(hub, outbox, registry, 500);
        broadcaster.initializeCursor();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:7", received::add);
        try {
            registry.appendLocal(outbox, new RealtimeSignal("workspace:7", 1));
            outbox.add("workspace:7", 2);

            assertThat(broadcaster.pollOnce()).isEqualTo(1);
            assertThat(received).containsExactly(new RealtimeSignal("workspace:7", 2));
            assertThat(broadcaster.currentCursor()).isEqualTo(2);
            assertThat(registry.trackedCount()).isZero();
            assertThat(broadcaster.pollOnce()).isZero();
        } finally {
            subscription.close();
        }
    }

    @Test
    void pollFailureIsContainedAndLaterRowsAreBroadcastAfterRecovery() {
        InMemoryRealtimeOutbox outbox = new InMemoryRealtimeOutbox();
        RealtimeHub hub = new RealtimeHub();
        RealtimeClusterBroadcaster broadcaster = new RealtimeClusterBroadcaster(
                hub, outbox, new RealtimeLocalPublicationRegistry(true), 500);
        broadcaster.initializeCursor();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:9", received::add);
        try {
            outbox.failReads(true);
            outbox.add("workspace:9", 1);
            assertThat(broadcaster.pollOnce()).isZero();
            assertThat(received).isEmpty();

            outbox.failReads(false);
            assertThat(broadcaster.pollOnce()).isEqualTo(1);
            assertThat(received).containsExactly(new RealtimeSignal("workspace:9", 1));
        } finally {
            subscription.close();
        }
    }

    @Test
    void rejectedPollConfigurationFailsAtConstruction() {
        RealtimeHub hub = new RealtimeHub();
        InMemoryRealtimeOutbox outbox = new InMemoryRealtimeOutbox();
        RealtimeLocalPublicationRegistry registry = new RealtimeLocalPublicationRegistry(true);

        assertThatThrownBy(() -> new RealtimeClusterBroadcaster(hub, outbox, registry, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("right-hand.realtime.cluster-poll-ms");
    }
}
