package com.righthand.provider.tokenhub;

import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

final class TokenHubMediaPolling {
    private final long intervalMillis;
    private final long timeoutMillis;

    TokenHubMediaPolling(long intervalMillis, long timeoutMillis) {
        if (intervalMillis <= 0) {
            throw new IllegalArgumentException("TokenHub media poll interval must be positive.");
        }
        if (timeoutMillis <= 0) {
            throw new IllegalArgumentException("TokenHub media poll timeout must be positive.");
        }
        this.intervalMillis = intervalMillis;
        this.timeoutMillis = timeoutMillis;
    }

    <T> T await(String taskId, Supplier<Optional<T>> probe, TokenHubMediaHttpSupport.FailureFactory failure) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        while (true) {
            Optional<T> result = probe.get();
            if (result.isPresent()) {
                return result.get();
            }
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                throw failure.create(
                        TokenHubMediaHttpSupport.TASK_TIMEOUT,
                        "TokenHub media task did not complete within " + timeoutMillis
                                + " ms (taskId " + TokenHubMediaHttpSupport.safeField(taskId, 128) + ").",
                        null,
                        false);
            }
            try {
                TimeUnit.NANOSECONDS.sleep(
                        Math.min(TimeUnit.MILLISECONDS.toNanos(intervalMillis), remainingNanos));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw failure.create(
                        TokenHubMediaHttpSupport.TASK_POLL_INTERRUPTED,
                        "TokenHub media task polling was interrupted (taskId "
                                + TokenHubMediaHttpSupport.safeField(taskId, 128) + ").",
                        exception,
                        false);
            }
        }
    }
}
