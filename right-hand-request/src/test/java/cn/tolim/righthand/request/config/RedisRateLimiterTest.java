package cn.tolim.righthand.request.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisRateLimiterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);

    @Test
    void admitsWhenTheScriptRecordsTheAcquisition() {
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
                .thenReturn(1L);
        RedisRateLimiter limiter = new RedisRateLimiter(redis, 2, Duration.ofMinutes(1));

        assertTrue(limiter.tryAcquire("user:alice:tasks"));
    }

    @Test
    void rejectsWhenTheWindowIsFull() {
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
                .thenReturn(0L);
        RedisRateLimiter limiter = new RedisRateLimiter(redis, 2, Duration.ofMinutes(1));

        assertFalse(limiter.tryAcquire("user:alice:tasks"));
    }

    @Test
    void admitsWhenRedisIsUnavailable() {
        when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
                .thenThrow(new RedisConnectionFailureException("down"));
        RedisRateLimiter limiter = new RedisRateLimiter(redis, 2, Duration.ofMinutes(1));

        assertTrue(limiter.tryAcquire("user:alice:tasks"));
        assertTrue(limiter.tryAcquire("user:alice:tasks"));
    }
}
