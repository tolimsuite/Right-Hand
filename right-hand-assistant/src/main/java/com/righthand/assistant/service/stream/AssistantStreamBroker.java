package com.righthand.assistant.service.stream;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AssistantStreamBroker {
    private final Object monitor = new Object();
    private final Map<Long, List<Listener>> listenersByRun = new HashMap<>();

    public AssistantStreamSubscription subscribe(long runId, Runnable listener) {
        Listener entry = new Listener(runId, listener);
        synchronized (monitor) {
            listenersByRun.computeIfAbsent(runId, key -> new ArrayList<>()).add(entry);
        }
        return new AssistantStreamSubscription(() -> remove(entry));
    }

    public void publishAfterCommit(long runId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(runId);
                }
            });
        } else {
            publish(runId);
        }
    }

    public void publish(long runId) {
        List<Listener> snapshot;
        synchronized (monitor) {
            List<Listener> listeners = listenersByRun.get(runId);
            if (listeners == null) {
                return;
            }
            snapshot = List.copyOf(listeners);
        }
        for (Listener listener : snapshot) {
            listener.listener().run();
        }
    }

    public int subscriberCount(long runId) {
        synchronized (monitor) {
            List<Listener> listeners = listenersByRun.get(runId);
            return listeners == null ? 0 : listeners.size();
        }
    }

    private void remove(Listener entry) {
        synchronized (monitor) {
            List<Listener> listeners = listenersByRun.get(entry.runId());
            if (listeners == null || !listeners.remove(entry)) {
                return;
            }
            if (listeners.isEmpty()) {
                listenersByRun.remove(entry.runId());
            }
        }
    }

    private record Listener(long runId, Runnable listener) {
    }
}
