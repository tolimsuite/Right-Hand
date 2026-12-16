package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.provider.core.text.TextProviderRetryPolicy;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

class TokenHubTextProviderRetryTest {

    @Test
    void doesNotRetryWhenFailureIsNotRetryable() {
        ScriptedTextClient client = new ScriptedTextClient(10, false, null);
        TextProviderException exception = catchThrowableOfType(
                TextProviderException.class,
                () -> client.completeWithRetry(
                        request(), new TextProviderRetryPolicy(3, Duration.ZERO, Duration.ZERO)));

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(exception.retryable()).isFalse();
        assertThat(client.attempts()).isEqualTo(1);
    }

    @Test
    void respectsRetryAfterAndSucceedsOnTheRetry() {
        Duration retryAfter = Duration.ofMillis(100);
        ScriptedTextClient client = new ScriptedTextClient(1, true, retryAfter);
        TextProviderRetryPolicy policy = new TextProviderRetryPolicy(3, Duration.ofMillis(1), Duration.ofMillis(5));
        TextProviderException firstFailure =
                new TextProviderException("TOKENHUB_RATE_LIMITED", "try later", null, true, retryAfter);
        assertThat(policy.delayBeforeRetry(1, firstFailure)).isEqualTo(retryAfter);

        long startedAt = System.nanoTime();
        TextProviderResult result = client.completeWithRetry(request(), policy);
        Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(result.content()).isEqualTo("ok after 2");
        assertThat(client.attempts()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(50));
    }

    @Test
    void stopsRetryingAtTheConfiguredAttemptLimit() {
        ScriptedTextClient client = new ScriptedTextClient(10, true, null);
        TextProviderException exception = catchThrowableOfType(
                TextProviderException.class,
                () -> client.completeWithRetry(
                        request(), new TextProviderRetryPolicy(3, Duration.ZERO, Duration.ZERO)));

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(client.attempts()).isEqualTo(3);
    }

    @Test
    void streamWithRetryDoesNotRetryAfterADeltaWasEmitted() {
        StreamFailureAfterDeltaClient client = new StreamFailureAfterDeltaClient();
        List<String> deltas = new CopyOnWriteArrayList<>();

        TextProviderException exception = catchThrowableOfType(
                TextProviderException.class,
                () -> client.streamWithRetry(
                        request(), deltas::add, new TextProviderRetryPolicy(3, Duration.ZERO, Duration.ZERO)));

        assertThat(exception).isNotNull();
        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(client.attempts()).isEqualTo(1);
        assertThat(deltas).containsExactly("partial");
    }

    @Test
    void streamWithRetryRetriesBeforeAnyEventWasEmittedAndSucceeds() {
        TransientStreamClient client = new TransientStreamClient();
        List<String> deltas = new CopyOnWriteArrayList<>();

        TextProviderResult result = client.streamWithRetry(
                request(), deltas::add, new TextProviderRetryPolicy(3, Duration.ZERO, Duration.ZERO));

        assertThat(client.attempts()).isEqualTo(2);
        assertThat(deltas).containsExactly("hello");
        assertThat(result.content()).isEqualTo("hello");
    }

    private static TextProviderRequest request() {
        return new TextProviderRequest(
                "tokenhub",
                "http://127.0.0.1:1",
                "test-api-key",
                "hunyuan-text-test",
                List.of(new TextProviderMessage("user", "Hi")));
    }

    private static final class ScriptedTextClient implements TextProviderClient {
        private final int failures;
        private final boolean retryable;
        private final Duration retryAfter;
        private int attempts;

        private ScriptedTextClient(int failures, boolean retryable, Duration retryAfter) {
            this.failures = failures;
            this.retryable = retryable;
            this.retryAfter = retryAfter;
        }

        @Override
        public String protocol() {
            return "scripted";
        }

        @Override
        public TextProviderResult complete(TextProviderRequest request) {
            attempts++;
            if (attempts <= failures) {
                throw new TextProviderException(
                        "TOKENHUB_RATE_LIMITED", "try later", null, retryable, retryAfter);
            }
            return new TextProviderResult("ok after " + attempts);
        }

        private int attempts() {
            return attempts;
        }
    }

    private static final class StreamFailureAfterDeltaClient implements StreamingTextProviderClient {
        private int attempts;

        @Override
        public String protocol() {
            return "stream-failure-after-delta";
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            return stream(request, deltaListener, StreamCancellationToken.NONE);
        }

        @Override
        public TextProviderResult stream(
                TextProviderRequest request, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
            attempts++;
            deltaListener.onDelta("partial");
            throw new TextProviderException(
                    "TOKENHUB_RATE_LIMITED", "try later", null, true, Duration.ZERO);
        }

        private int attempts() {
            return attempts;
        }
    }

    private static final class TransientStreamClient implements StreamingTextProviderClient {
        private int attempts;

        @Override
        public String protocol() {
            return "transient-stream";
        }

        @Override
        public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
            return stream(request, deltaListener, StreamCancellationToken.NONE);
        }

        @Override
        public TextProviderResult stream(
                TextProviderRequest request, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
            attempts++;
            if (attempts == 1) {
                throw new TextProviderException(
                        "TOKENHUB_RATE_LIMITED", "try later", null, true, Duration.ZERO);
            }
            deltaListener.onDelta("hello");
            return new TextProviderResult("hello");
        }

        private int attempts() {
            return attempts;
        }
    }
}
