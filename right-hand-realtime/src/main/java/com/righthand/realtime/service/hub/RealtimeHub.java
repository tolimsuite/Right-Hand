package com.righthand.realtime.service.hub;

import com.righthand.realtime.service.outbox.RealtimeSignalOutbox;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class RealtimeHub {
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeHub.class);

    private final Object monitor = new Object();
    private final Map<String, List<Listener>> listenersByChannel = new HashMap<>();
    private final RealtimeSignalOutbox outbox;
    private final RealtimeLocalPublicationRegistry localPublications;

    public RealtimeHub() {
        this.outbox = null;
        this.localPublications = null;
    }

    @Autowired
    public RealtimeHub(
            ObjectProvider<RealtimeSignalOutbox> outboxProvider,
            ObjectProvider<RealtimeLocalPublicationRegistry> localPublicationsProvider) {
        this.outbox = outboxProvider.getIfAvailable();
        this.localPublications = localPublicationsProvider.getIfAvailable();
    }

    public RealtimeSubscription subscribe(String channel, Consumer<RealtimeSignal> listener) {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        if (listener == null) {
            throw new IllegalArgumentException("listener must not be null");
        }
        Listener entry = new Listener(channel, listener);
        synchronized (monitor) {
            listenersByChannel.computeIfAbsent(channel, key -> new ArrayList<>()).add(entry);
        }
        return new RealtimeSubscription(() -> remove(entry));
    }

    public void publish(RealtimeSignal signal) {
        if (signal == null) {
            throw new IllegalArgumentException("signal must not be null");
        }
        List<Listener> snapshot;
        synchronized (monitor) {
            List<Listener> channelListeners = listenersByChannel.get(signal.channel());
            if (channelListeners == null) {
                return;
            }
            snapshot = List.copyOf(channelListeners);
        }
        for (Listener listener : snapshot) {
            listener.listener().accept(signal);
        }
    }

    public void publishAfterCommit(RealtimeSignal signal) {
        if (signal == null) {
            throw new IllegalArgumentException("signal must not be null");
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException(
                    "Realtime signal requires an active transaction: channel=" + signal.channel() + " seq=" + signal.seq());
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                persistOutboxAndPublish(signal);
            }
        });
    }

    private void persistOutboxAndPublish(RealtimeSignal signal) {
        if (outbox != null) {
            try {
                if (localPublications != null) {
                    localPublications.appendLocal(outbox, signal);
                } else {
                    outbox.append(signal.channel(), signal.seq());
                }
            } catch (RuntimeException exception) {
                LOG.warn(
                        "Realtime outbox persistence failed channel={} seq={}",
                        signal.channel(),
                        signal.seq(),
                        exception);
            }
        }
        publish(signal);
    }

    public int subscriberCount(String channel) {
        if (channel == null || channel.isBlank()) {
            throw new IllegalArgumentException("channel must not be blank");
        }
        synchronized (monitor) {
            List<Listener> channelListeners = listenersByChannel.get(channel);
            return channelListeners == null ? 0 : channelListeners.size();
        }
    }

    private void remove(Listener entry) {
        synchronized (monitor) {
            List<Listener> channelListeners = listenersByChannel.get(entry.channel());
            if (channelListeners == null || !channelListeners.remove(entry)) {
                return;
            }
            if (channelListeners.isEmpty()) {
                listenersByChannel.remove(entry.channel());
            }
        }
    }

    private record Listener(String channel, Consumer<RealtimeSignal> listener) {
    }
}
