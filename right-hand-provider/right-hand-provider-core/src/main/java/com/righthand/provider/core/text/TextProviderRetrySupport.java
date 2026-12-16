package com.righthand.provider.core.text;

import java.util.concurrent.atomic.AtomicBoolean;

public final class TextProviderRetrySupport {
    private TextProviderRetrySupport() {
    }

    public static TextProviderResult complete(
            TextProviderClient client, TextProviderRequest request, TextProviderRetryPolicy policy) {
        TextProviderRetryPolicy effective = policy == null ? TextProviderRetryPolicy.NONE : policy;
        for (int attempt = 1; ; attempt++) {
            try {
                return client.complete(request);
            } catch (TextProviderException exception) {
                if (attempt >= effective.maxAttempts() || !exception.retryable()) {
                    throw exception;
                }
                sleep(effective.delayBeforeRetry(attempt, exception), exception);
            }
        }
    }

    public static TextProviderResult stream(
            StreamingTextProviderClient client,
            TextProviderRequest request,
            StreamingTextProviderClient.DeltaListener listener,
            StreamCancellationToken cancellationToken,
            TextProviderRetryPolicy policy) {
        TextProviderRetryPolicy effective = policy == null ? TextProviderRetryPolicy.NONE : policy;
        StreamCancellationToken cancellation = cancellationToken == null
                ? StreamCancellationToken.NONE
                : cancellationToken;
        for (int attempt = 1; ; attempt++) {
            AtomicBoolean emitted = new AtomicBoolean(false);
            StreamingTextProviderClient.DeltaListener observed =
                    new StreamingTextProviderClient.DeltaListener() {
                        @Override
                        public void onDelta(String delta) {
                            emitted.set(true);
                            listener.onDelta(delta);
                        }

                        @Override
                        public void onReasoningDelta(String delta) {
                            emitted.set(true);
                            listener.onReasoningDelta(delta);
                        }

                        @Override
                        public void onToolCallDelta(TextProviderToolCallDelta delta) {
                            emitted.set(true);
                            listener.onToolCallDelta(delta);
                        }

                        @Override
                        public void onUsage(TextProviderUsage usage) {
                            emitted.set(true);
                            listener.onUsage(usage);
                        }
                    };
            try {
                return client.stream(request, observed, cancellation);
            } catch (TextProviderException exception) {
                if (attempt >= effective.maxAttempts() || !exception.retryable() || emitted.get()) {
                    throw exception;
                }
                sleep(effective.delayBeforeRetry(attempt, exception), exception);
            }
        }
    }

    private static void sleep(java.time.Duration delay, TextProviderException exception) {
        if (delay == null || delay.isZero() || delay.isNegative()) {
            return;
        }
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw exception;
        }
    }
}
