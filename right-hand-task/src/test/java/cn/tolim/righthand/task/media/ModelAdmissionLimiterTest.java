package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelAdmissionLimiterTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final String KEY = "images:flux-1";

    private final MutableClock clock = new MutableClock(NOW);
    private final ModelAdmissionLimiter limiter = new ModelAdmissionLimiter(2, clock);

    @Test
    void rejectsALeaseBeyondTheConcurrencyLimit() {
        assertTrue(limiter.acquire(KEY, Duration.ofMinutes(1)).isPresent());
        assertTrue(limiter.acquire(KEY, Duration.ofMinutes(1)).isPresent());

        assertEquals(Optional.empty(), limiter.acquire(KEY, Duration.ofMinutes(1)));
    }

    @Test
    void freesTheSlotWhenALeaseIsReleased() {
        ModelAdmissionLimiter.Lease lease = limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();
        limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();
        assertEquals(Optional.empty(), limiter.acquire(KEY, Duration.ofMinutes(1)));

        limiter.release(lease);

        assertTrue(limiter.acquire(KEY, Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void reclaimsALeaseAfterItsTimeToLive() {
        limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();
        limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();

        clock.advance(Duration.ofMinutes(1));

        assertTrue(limiter.acquire(KEY, Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void keepsTheLimitPerKey() {
        limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();
        limiter.acquire(KEY, Duration.ofMinutes(1)).orElseThrow();

        assertTrue(limiter.acquire("images:other", Duration.ofMinutes(1)).isPresent());
        assertEquals(Optional.empty(), limiter.acquire(KEY, Duration.ofMinutes(1)));
    }

    @Test
    void ignoresTheReleaseOfAnUnknownLease() {
        limiter.release(new ModelAdmissionLimiter.Lease(KEY, 99L, NOW.plusSeconds(60)));
        limiter.release(null);

        assertTrue(limiter.acquire(KEY, Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void rejectsInvalidConstruction() {
        assertThrows(BizException.class, () -> new ModelAdmissionLimiter(0, clock));
        assertThrows(BizException.class, () -> new ModelAdmissionLimiter(1, null));
        assertThrows(BizException.class, () -> limiter.acquire(" ", Duration.ofMinutes(1)));
        assertThrows(BizException.class, () -> limiter.acquire(KEY, Duration.ZERO));
        assertThrows(BizException.class, () -> limiter.acquire(KEY, null));
        assertThrows(BizException.class, () -> new ModelAdmissionLimiter.Lease(" ", 1L, NOW));
        assertThrows(BizException.class, () -> new ModelAdmissionLimiter.Lease(KEY, 1L, null));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> limiter.acquire(KEY, Duration.ZERO)).errorCode());
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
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
            return now;
        }
    }
}
