package com.righthand.provider.core.text;

import java.time.Duration;

public record TextProviderRetryPolicy(int maxAttempts, Duration initialBackoff, Duration maxBackoff) {
    public static final TextProviderRetryPolicy NONE =
            new TextProviderRetryPolicy(1, Duration.ZERO, Duration.ZERO);
    public static final TextProviderRetryPolicy DEFAULT =
            new TextProviderRetryPolicy(3, Duration.ofMillis(500), Duration.ofSeconds(5));

    public TextProviderRetryPolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1.");
        }
        if (initialBackoff == null || initialBackoff.isNegative()) {
            throw new IllegalArgumentException("initialBackoff must not be negative.");
        }
        if (maxBackoff == null || maxBackoff.isNegative()) {
            throw new IllegalArgumentException("maxBackoff must not be negative.");
        }
    }

    public Duration delayBeforeRetry(int failedAttempt, TextProviderException exception) {
        if (exception != null && exception.retryAfter() != null && !exception.retryAfter().isNegative()) {
            return exception.retryAfter();
        }
        if (initialBackoff.isZero() || failedAttempt < 1) {
            return Duration.ZERO;
        }
        long multiplier = 1L << Math.min(failedAttempt - 1, 20);
        Duration delay = initialBackoff.multipliedBy(multiplier);
        return delay.compareTo(maxBackoff) > 0 ? maxBackoff : delay;
    }
}
