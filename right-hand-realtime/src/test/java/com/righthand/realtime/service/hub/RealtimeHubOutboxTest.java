package com.righthand.realtime.service.hub;

import static org.assertj.core.api.Assertions.assertThat;
import com.righthand.realtime.service.outbox.InMemoryRealtimeOutbox;
import com.righthand.realtime.service.outbox.RealtimeOutboxEntry;
import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class RealtimeHubOutboxTest {
    @Test
    void afterCommitPersistsOutboxBeforeLocalPublish() {
        InMemoryRealtimeOutbox outbox = new InMemoryRealtimeOutbox();
        RealtimeLocalPublicationRegistry registry = new RealtimeLocalPublicationRegistry(true);
        RealtimeHub hub = hub(outbox, registry);
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:3", received::add);
        TransactionSynchronizationManager.initSynchronization();
        try {
            RealtimeSignal signal = new RealtimeSignal("workspace:3", 4);
            hub.publishAfterCommit(signal);
            assertThat(outbox.latestId()).isZero();
            assertThat(received).isEmpty();

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(outbox.readAfter(0, 10)).extracting(RealtimeOutboxEntry::signal).containsExactly(signal);
            assertThat(received).containsExactly(signal);
            assertThat(registry.trackedCount()).isEqualTo(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            subscription.close();
        }
    }

    @Test
    void afterCommitOutboxFailureDoesNotBlockLocalPublish() {
        RealtimeSignalOutbox failingOutbox = new RealtimeSignalOutbox() {
            @Override
            public OptionalLong append(String channel, long seq) {
                throw new IllegalStateException("outbox unavailable");
            }

            @Override
            public long latestId() {
                return 0;
            }

            @Override
            public List<RealtimeOutboxEntry> readAfter(long afterId, int limit) {
                return List.of();
            }

            @Override
            public List<RealtimeSignal> readHistory(String channel, long afterSeq, int limit) {
                return List.of();
            }
        };
        RealtimeHub hub = hub(failingOutbox, new RealtimeLocalPublicationRegistry(true));
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:4", received::add);
        TransactionSynchronizationManager.initSynchronization();
        try {
            RealtimeSignal signal = new RealtimeSignal("workspace:4", 1);
            hub.publishAfterCommit(signal);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(received).containsExactly(signal);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            subscription.close();
        }
    }

    private static RealtimeHub hub(
            RealtimeSignalOutbox outbox, RealtimeLocalPublicationRegistry registry) {
        return new RealtimeHub(provider(outbox), provider(registry));
    }

    private static <T> ObjectProvider<T> provider(T value) {
        return new ObjectProvider<>() {
            @Override
            public T getObject() {
                return value;
            }

            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public java.util.Iterator<T> iterator() {
                return java.util.List.of(value).iterator();
            }
        };
    }
}
