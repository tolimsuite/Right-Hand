package cn.tolim.righthand.communal.retry;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BackoffTest {

    @Test
    void fixedBackoffReturnsConfiguredDelay() {
        BackoffPolicy policy = FixedBackoff.of(Duration.ofMillis(200));
        assertEquals(Duration.ofMillis(200), policy.delay(1));
        assertEquals(Duration.ofMillis(200), policy.delay(5));
    }

    @Test
    void exponentialBackoffDoublesAndCaps() {
        BackoffPolicy policy = ExponentialBackoff.of(Duration.ofMillis(100), 2.0, Duration.ofSeconds(1));
        assertEquals(Duration.ofMillis(100), policy.delay(1));
        assertEquals(Duration.ofMillis(200), policy.delay(2));
        assertEquals(Duration.ofMillis(400), policy.delay(3));
        assertEquals(Duration.ofSeconds(1), policy.delay(5));
    }

    @Test
    void rejectsInvalidAttemptsAndConfiguration() {
        assertThrows(BizException.class, () -> FixedBackoff.of(Duration.ofMillis(100)).delay(0));
        assertThrows(BizException.class, () -> FixedBackoff.of(Duration.ZERO));
        assertThrows(BizException.class,
                () -> ExponentialBackoff.of(Duration.ofSeconds(1), 0.5, Duration.ofSeconds(2)));
    }
}
