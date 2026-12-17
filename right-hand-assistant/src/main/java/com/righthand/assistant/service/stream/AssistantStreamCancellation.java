package com.righthand.assistant.service.stream;

import com.righthand.provider.core.text.StreamCancellationToken;
import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AssistantStreamCancellation implements StreamCancellationToken {
    private static final Logger LOG = LoggerFactory.getLogger(AssistantStreamCancellation.class);

    private final Object monitor = new Object();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final List<Closeable> actions = new ArrayList<>();

    public boolean cancel() {
        List<Closeable> snapshot;
        synchronized (monitor) {
            if (!cancelled.compareAndSet(false, true)) {
                return false;
            }
            snapshot = List.copyOf(actions);
            actions.clear();
        }
        for (Closeable action : snapshot) {
            close(action);
        }
        return true;
    }

    @Override
    public boolean isCancelled() {
        return cancelled.get();
    }

    @Override
    public void onCancel(Closeable action) {
        boolean runNow;
        synchronized (monitor) {
            if (cancelled.get()) {
                runNow = true;
            } else {
                actions.add(action);
                runNow = false;
            }
        }
        if (runNow) {
            close(action);
        }
    }

    private static void close(Closeable action) {
        try {
            action.close();
        } catch (IOException exception) {
            LOG.warn("Assistant stream cancellation resource close failed", exception);
        }
    }
}
