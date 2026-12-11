package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlidingWindowRateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final Instant START = Instant.parse("2026-12-12T00:00:00Z");

    private final MutableClock clock = new MutableClock(START);

    @Test
    void admitsUpToTheLimitWithinTheWindow() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(2, WINDOW, clock);

        assertTrue(limiter.tryAcquire("10.0.0.1"));
        assertTrue(limiter.tryAcquire("10.0.0.1"));
        assertFalse(limiter.tryAcquire("10.0.0.1"));
    }

    @Test
    void admitsAgainAfterTheOldestAdmissionLeavesTheWindow() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(1, WINDOW, clock);
        assertTrue(limiter.tryAcquire("10.0.0.1"));

        clock.advance(Duration.ofSeconds(59));
        assertFalse(limiter.tryAcquire("10.0.0.1"));

        clock.advance(Duration.ofSeconds(1));
        assertTrue(limiter.tryAcquire("10.0.0.1"));
    }

    @Test
    void keepsCountersIndependentPerKey() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(1, WINDOW, clock);

        assertTrue(limiter.tryAcquire("10.0.0.1"));
        assertTrue(limiter.tryAcquire("10.0.0.2"));
        assertFalse(limiter.tryAcquire("10.0.0.1"));
        assertFalse(limiter.tryAcquire("10.0.0.2"));
    }

    @Test
    void rejectsABlankKey() {
        SlidingWindowRateLimiter limiter = new SlidingWindowRateLimiter(1, WINDOW, clock);

        BizException exception = assertThrows(BizException.class, () -> limiter.tryAcquire(" "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
    }

    @Test
    void rejectsAnInvalidConfiguration() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SlidingWindowRateLimiter(0, WINDOW, clock)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SlidingWindowRateLimiter(1, Duration.ZERO, clock)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new SlidingWindowRateLimiter(1, WINDOW, null)).errorCode());
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
