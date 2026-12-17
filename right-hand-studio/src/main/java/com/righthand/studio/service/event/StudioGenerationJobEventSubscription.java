package com.righthand.studio.service.event;

import java.util.concurrent.atomic.AtomicBoolean;

public final class StudioGenerationJobEventSubscription implements AutoCloseable {
    private final Runnable closeAction;
    private final AtomicBoolean closed = new AtomicBoolean();

    StudioGenerationJobEventSubscription(Runnable closeAction) {
        this.closeAction = closeAction;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            closeAction.run();
        }
    }
}
