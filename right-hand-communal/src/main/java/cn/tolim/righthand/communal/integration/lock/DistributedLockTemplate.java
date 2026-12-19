package cn.tolim.righthand.communal.integration.lock;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DistributedLockTemplate {
    public static final String KEY_PREFIX = "right-hand:lock:";

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    public <T> T tryExecute(String bizKey, long ttl, TimeUnit unit, Supplier<T> action) {
        if (bizKey == null || bizKey.isEmpty()) {
            throw new IllegalArgumentException("bizKey 不能为空");
        }
        String lockKey = KEY_PREFIX + bizKey;
        String token = UUID.randomUUID().toString();
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, token, ttl, unit);
        if (acquired == null || !acquired) {
            return null;
        }
        try {
            return action.get();
        } finally {
            try {
                Long released = stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey), token);
                if (released == null || released == 0L) {
                    log.warn("分布式锁释放时已非当前持有者, lockKey={}, token={}", lockKey, token);
                }
            } catch (Exception e) {
                log.error("分布式锁释放异常, lockKey={}", lockKey, e);
            }
        }
    }

    public <T> T tryExecuteOrFail(String bizKey, long ttl, TimeUnit unit, Supplier<T> action, String failMessage) {
        String lockKey = KEY_PREFIX + bizKey;
        String token = UUID.randomUUID().toString();
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, token, ttl, unit);
        if (acquired == null || !acquired) {
            throw new RuntimeException(failMessage != null ? failMessage : "系统繁忙");
        }
        try {
            return action.get();
        } finally {
            try {
                stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey), token);
            } catch (Exception ignore) {
                log.warn("分布式锁释放异常, lockKey={}", lockKey);
            }
        }
    }
}
