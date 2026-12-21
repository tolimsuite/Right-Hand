package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.support.i18n.Messages;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

final class TextResponseDeadline extends FilterInputStream {
    private static final ScheduledThreadPoolExecutor TIMER;

    static {
        TIMER = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "text-response-deadline");
            thread.setDaemon(true);
            return thread;
        });
        TIMER.setRemoveOnCancelPolicy(true);
    }

    private final ScheduledFuture<?> timeout;
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile boolean expired;

    TextResponseDeadline(InputStream input, long millis) {
        super(input);
        if (millis <= 0)
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.media.provider.text_response_deadline.1"));
        timeout = TIMER.schedule(
                () -> {
                    expired = true;
                    try {
                        close();
                    } catch (IOException ignored) {
                    }
                },
                millis,
                TimeUnit.MILLISECONDS);
    }

    private void requireOpen() throws IOException {
        if (expired)
            throw new java.io.InterruptedIOException(
                    Messages.get("error.application_core.media.provider.text_response_deadline.2"));
        if (closed.get())
            throw new IOException(Messages.get("error.application_core.media.provider.text_response_deadline.3"));
    }

    @Override
    public int read() throws IOException {
        requireOpen();
        int value = in.read();
        requireOpen();
        return value;
    }

    @Override
    public int read(byte[] bytes, int offset, int length) throws IOException {
        requireOpen();
        int count = in.read(bytes, offset, length);
        requireOpen();
        return count;
    }

    @Override
    public void close() throws IOException {
        if (closed.compareAndSet(false, true)) {
            if (timeout != null) timeout.cancel(false);
            in.close();
        }
    }
}
