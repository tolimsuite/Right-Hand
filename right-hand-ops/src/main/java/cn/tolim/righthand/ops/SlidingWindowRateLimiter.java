package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

// Ported from zhush-boot4-ai-parent, the gateway chain admits requests through a sliding window before quota checks.
public final class SlidingWindowRateLimiter {

    private final int limit;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> acquisitions = new ConcurrentHashMap<>();

    public SlidingWindowRateLimiter(int limit, Duration window, Clock clock) {
        this.limit = Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.notNull(window, "window");
        Validate.isTrue(!window.isZero() && !window.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "window");
        this.window = window;
        this.clock = Validate.notNull(clock, "clock");
    }

    public boolean tryAcquire(String key) {
        Validate.notBlank(key, "key");
        Instant now = clock.instant();
        boolean[] acquired = new boolean[1];
        acquisitions.compute(key, (ignored, timestamps) -> {
            Deque<Instant> admitted = timestamps == null ? new ArrayDeque<>() : timestamps;
            Instant cutoff = now.minus(window);
            while (!admitted.isEmpty() && !admitted.peekFirst().isAfter(cutoff)) {
                admitted.pollFirst();
            }
            if (admitted.size() < limit) {
                admitted.addLast(now);
                acquired[0] = true;
            }
            return admitted;
        });
        return acquired[0];
    }
}
