package com.righthand.assistant.service.stream;

import java.util.concurrent.atomic.AtomicBoolean;

public final class AssistantStreamSubscription implements AutoCloseable {
    private final Runnable closeAction;
    private final AtomicBoolean closed = new AtomicBoolean();

    AssistantStreamSubscription(Runnable closeAction) {
        this.closeAction = closeAction;
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            closeAction.run();
        }
    }
}
