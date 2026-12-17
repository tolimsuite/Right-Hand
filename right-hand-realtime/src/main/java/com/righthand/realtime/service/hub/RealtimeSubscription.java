package com.righthand.realtime.service.hub;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RealtimeSubscription implements AutoCloseable {
    private final Runnable unsubscribe;
    private final AtomicBoolean closed = new AtomicBoolean();

    RealtimeSubscription(Runnable unsubscribe) {
        this.unsubscribe = unsubscribe;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            unsubscribe.run();
        }
    }
}
