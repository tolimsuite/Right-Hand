package com.righthand.realtime.service.hub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class RealtimeHubTest {
    @Test
    void publishDeliversOnlyToSubscribersOnTheSameChannel() {
        RealtimeHub hub = new RealtimeHub();
        List<RealtimeSignal> first = new CopyOnWriteArrayList<>();
        List<RealtimeSignal> second = new CopyOnWriteArrayList<>();
        List<RealtimeSignal> otherChannel = new CopyOnWriteArrayList<>();
        RealtimeSubscription firstSubscription = hub.subscribe("workspace:1", first::add);
        RealtimeSubscription secondSubscription = hub.subscribe("workspace:1", second::add);
        RealtimeSubscription otherSubscription = hub.subscribe("workspace:2", otherChannel::add);
        try {
            RealtimeSignal signal = new RealtimeSignal("workspace:1", 4);
            hub.publish(signal);
            assertThat(first).containsExactly(signal);
            assertThat(second).containsExactly(signal);
            assertThat(otherChannel).isEmpty();
            assertThat(hub.subscriberCount("workspace:1")).isEqualTo(2);
        } finally {
            firstSubscription.close();
            secondSubscription.close();
            otherSubscription.close();
        }
        assertThat(hub.subscriberCount("workspace:1")).isZero();
        assertThat(hub.subscriberCount("workspace:2")).isZero();
    }

    @Test
    void closingSubscriptionStopsDeliveryAndIsIdempotent() {
        RealtimeHub hub = new RealtimeHub();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("workspace:3", received::add);
        assertThat(hub.subscriberCount("workspace:3")).isEqualTo(1);

        subscription.close();
        subscription.close();
        hub.publish(new RealtimeSignal("workspace:3", 1));

        assertThat(received).isEmpty();
        assertThat(hub.subscriberCount("workspace:3")).isZero();
    }

    @Test
    void publishAfterCommitWaitsForCommitAndIsDiscardedWithoutCommit() {
        RealtimeHub hub = new RealtimeHub();
        List<RealtimeSignal> received = new CopyOnWriteArrayList<>();
        RealtimeSubscription subscription = hub.subscribe("image-generation:7", received::add);
        TransactionSynchronizationManager.initSynchronization();
        try {
            RealtimeSignal signal = new RealtimeSignal("image-generation:7", 2);
            hub.publishAfterCommit(signal);
            assertThat(received).isEmpty();
            assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);

            TransactionSynchronizationManager.clearSynchronization();
            assertThat(received).isEmpty();

            TransactionSynchronizationManager.initSynchronization();
            hub.publishAfterCommit(signal);
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
            assertThat(received).containsExactly(signal);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            subscription.close();
        }
    }

    @Test
    void publishAfterCommitRequiresActiveTransactionSynchronization() {
        RealtimeHub hub = new RealtimeHub();
        RealtimeSignal signal = new RealtimeSignal("workspace:1", 1);

        assertThatThrownBy(() -> hub.publishAfterCommit(signal))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("active transaction");
    }

    @Test
    void concurrentPublishDeliversEverySignalToEveryListener() throws Exception {
        RealtimeHub hub = new RealtimeHub();
        int listenerCount = 4;
        int publisherCount = 4;
        int signalsPerPublisher = 50;
        List<List<RealtimeSignal>> receivedByListener = new ArrayList<>();
        List<RealtimeSubscription> subscriptions = new ArrayList<>();
        for (int i = 0; i < listenerCount; i++) {
            List<RealtimeSignal> listenerSignals = new CopyOnWriteArrayList<>();
            receivedByListener.add(listenerSignals);
            subscriptions.add(hub.subscribe("workspace:9", listenerSignals::add));
        }
        ExecutorService publishers = Executors.newFixedThreadPool(publisherCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int publisher = 0; publisher < publisherCount; publisher++) {
                int publisherIndex = publisher;
                futures.add(publishers.submit(() -> {
                    start.await();
                    for (int i = 0; i < signalsPerPublisher; i++) {
                        hub.publish(new RealtimeSignal(
                                "workspace:9", 1L + publisherIndex * signalsPerPublisher + i));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
            for (List<RealtimeSignal> listenerSignals : receivedByListener) {
                assertThat(listenerSignals).hasSize(publisherCount * signalsPerPublisher);
            }
        } finally {
            publishers.shutdownNow();
            subscriptions.forEach(RealtimeSubscription::close);
        }
        assertThat(hub.subscriberCount("workspace:9")).isZero();
    }
}
