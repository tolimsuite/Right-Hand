package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public final class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    private static final String KEY_PREFIX = "right-hand:rate_limit:v1:";
    private static final long WARN_INTERVAL_MILLIS = 60_000L;
    private static final RedisScript<Long> ACQUIRE = new DefaultRedisScript<>("""
            local key = KEYS[1]
            local limit = tonumber(ARGV[1])
            local windowMillis = tonumber(ARGV[2])
            local member = ARGV[3]
            local time = redis.call('TIME')
            local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
            redis.call('ZREMRANGEBYSCORE', key, 0, now - windowMillis)
            local admitted = redis.call('ZCARD', key)
            redis.call('PEXPIRE', key, windowMillis)
            if admitted >= limit then
                return 0
            end
            redis.call('ZADD', key, now, member)
            return 1
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int limit;
    private final Duration window;
    private final AtomicLong lastWarnAt = new AtomicLong();

    public RedisRateLimiter(StringRedisTemplate redis, int limit, Duration window) {
        this.redis = Validate.notNull(redis, "redis");
        this.limit = Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Validate.notNull(window, "window");
        Validate.isTrue(!window.isZero() && !window.isNegative(),
                CommunalErrorCode.INVALID_ARGUMENT, "window");
        this.window = window;
    }

    @Override
    public boolean tryAcquire(String key) {
        Validate.notBlank(key, "key");
        try {
            Long admitted = redis.execute(ACQUIRE, List.of(KEY_PREFIX + key), String.valueOf(limit),
                    String.valueOf(window.toMillis()), UUID.randomUUID().toString());
            return admitted != null && admitted == 1L;
        } catch (RuntimeException exception) {
            // A Redis outage must not stop business writes; limiting degrades to admission and is reported once per minute.
            warnAtMostOncePerMinute(key, exception);
            return true;
        }
    }

    private void warnAtMostOncePerMinute(String key, RuntimeException exception) {
        long now = System.currentTimeMillis();
        long last = lastWarnAt.get();
        if (now - last < WARN_INTERVAL_MILLIS || !lastWarnAt.compareAndSet(last, now)) {
            return;
        }
        log.warn("rate limiter degraded key={} error={}", key, exception.getClass().getSimpleName());
    }
}
