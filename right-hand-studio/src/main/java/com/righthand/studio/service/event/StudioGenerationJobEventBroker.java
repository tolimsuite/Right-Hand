package com.righthand.studio.service.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class StudioGenerationJobEventBroker {
    private final Object monitor = new Object();
    private final Map<Long, List<Listener>> listenersByJob = new HashMap<>();

    public StudioGenerationJobEventSubscription subscribe(long jobId, Runnable listener) {
        Listener entry = new Listener(jobId, listener);
        synchronized (monitor) {
            listenersByJob.computeIfAbsent(jobId, key -> new ArrayList<>()).add(entry);
        }
        return new StudioGenerationJobEventSubscription(() -> remove(entry));
    }

    public void publishAfterCommit(long jobId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(jobId);
                }
            });
        } else {
            publish(jobId);
        }
    }

    public int subscriberCount(long jobId) {
        synchronized (monitor) {
            List<Listener> listeners = listenersByJob.get(jobId);
            return listeners == null ? 0 : listeners.size();
        }
    }

    private void publish(long jobId) {
        List<Listener> snapshot;
        synchronized (monitor) {
            List<Listener> listeners = listenersByJob.get(jobId);
            if (listeners == null) {
                return;
            }
            snapshot = List.copyOf(listeners);
        }
        for (Listener listener : snapshot) {
            listener.listener().run();
        }
    }

    private void remove(Listener entry) {
        synchronized (monitor) {
            List<Listener> listeners = listenersByJob.get(entry.jobId());
            if (listeners == null || !listeners.remove(entry)) {
                return;
            }
            if (listeners.isEmpty()) {
                listenersByJob.remove(entry.jobId());
            }
        }
    }

    private record Listener(long jobId, Runnable listener) {
    }
}
