package cn.tolim.righthand.communal.integration.lock;

import cn.tolim.righthand.support.i18n.Messages;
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
            throw new IllegalArgumentException(
                    Messages.get("error.communal.integration.lock.distributed_lock_template.1"));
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
                    log.warn(Messages.get("log.communal.integration.lock.distributed_lock_template.1", lockKey, token));
                }
            } catch (Exception e) {
                log.error(Messages.get("log.communal.integration.lock.distributed_lock_template.2", lockKey), e);
            }
        }
    }

    public <T> T tryExecuteOrFail(String bizKey, long ttl, TimeUnit unit, Supplier<T> action, String failMessage) {
        String lockKey = KEY_PREFIX + bizKey;
        String token = UUID.randomUUID().toString();
        Boolean acquired = stringRedisTemplate.opsForValue().setIfAbsent(lockKey, token, ttl, unit);
        if (acquired == null || !acquired) {
            throw new RuntimeException(
                    failMessage != null
                            ? failMessage
                            : Messages.get(
                                    "error.application_core.billing.service.impl.account_update_service_impl.1"));
        }
        try {
            return action.get();
        } finally {
            try {
                stringRedisTemplate.execute(UNLOCK_SCRIPT, Collections.singletonList(lockKey), token);
            } catch (Exception ignore) {
                log.warn(Messages.get("log.communal.integration.lock.distributed_lock_template.2", lockKey));
            }
        }
    }
}
