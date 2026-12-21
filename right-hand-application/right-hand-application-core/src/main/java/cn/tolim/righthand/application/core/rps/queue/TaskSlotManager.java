package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.support.i18n.Messages;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskSlotManager {
    private static final String SLOT_COORDINATION_LOCK = "taskq:occ:coordination-lock";

    private final StringRedisTemplate stringRedisTemplate;
    private final RedissonClient redissonClient;

    private final AtomicBoolean singleKeyMode = new AtomicBoolean(false);

    public static final long SLOT_OCCUPANCY_TTL_MS = 180_000L;

    private static final DefaultRedisScript<Long> ACQUIRE_SCRIPT = new DefaultRedisScript<>(
            "local member = ARGV[3] " + "local score = ARGV[4] "
                    + "local now = ARGV[5] "
                    + "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', '(' .. now) "
                    + "redis.call('ZREMRANGEBYSCORE', KEYS[2], '-inf', '(' .. now) "
                    + "redis.call('ZREM', KEYS[1], member) "
                    + "redis.call('ZREM', KEYS[2], member) "
                    + "if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[1]) then return -1 end "
                    + "if redis.call('ZCARD', KEYS[2]) >= tonumber(ARGV[2]) then return -2 end "
                    + "redis.call('ZADD', KEYS[1], score, member) "
                    + "redis.call('ZADD', KEYS[2], score, member) "
                    + "return 1",
            Long.class);

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "redis.call('ZREM', KEYS[1], ARGV[1]) " + "redis.call('ZREM', KEYS[2], ARGV[1]) " + "return 1", Long.class);

    private static final DefaultRedisScript<Long> RENEW_SCRIPT = new DefaultRedisScript<>(
            "redis.call('ZADD', KEYS[1], 'XX', ARGV[2], ARGV[1]) "
                    + "redis.call('ZADD', KEYS[2], 'XX', ARGV[2], ARGV[1]) "
                    + "return 1",
            Long.class);

    private static final DefaultRedisScript<Long> EVICT_AND_COUNT_SCRIPT = new DefaultRedisScript<>(
            "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', '(' .. ARGV[1]) " + "return redis.call('ZCARD', KEYS[1])",
            Long.class);

    private static final DefaultRedisScript<Long> PREPARE_AND_COUNT_SCRIPT = new DefaultRedisScript<>(
            "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', '(' .. ARGV[2]) " + "redis.call('ZREM', KEYS[1], ARGV[1]) "
                    + "return redis.call('ZCARD', KEYS[1])",
            Long.class);

    private static final DefaultRedisScript<Long> RENEW_ONE_SCRIPT =
            new DefaultRedisScript<>("return redis.call('ZADD', KEYS[1], 'XX', ARGV[2], ARGV[1])", Long.class);

    public Long tryAcquire(Long taskId, Long userId, int globalLimit, int userLimit) {
        if (!singleKeyMode.get()) {
            try {
                List<String> keys = Arrays.asList(TaskQueueKeys.OCC_GLOBAL, TaskQueueKeys.userOccKey(userId));
                long now = System.currentTimeMillis();
                long score = now + SLOT_OCCUPANCY_TTL_MS;
                return stringRedisTemplate.execute(
                        ACQUIRE_SCRIPT,
                        keys,
                        String.valueOf(globalLimit),
                        String.valueOf(userLimit),
                        String.valueOf(taskId),
                        String.valueOf(score),
                        String.valueOf(now));
            } catch (Exception e) {
                if (!isCrossSlotError(e)) {
                    log.error(Messages.get("log.application_core.rps.queue.task_slot_manager.1", taskId), e);
                    return null;
                }
                singleKeyMode.set(true);
                log.info(Messages.get("log.application_core.rps.queue.task_slot_manager.2"));
            }
        }

        return tryAcquireSingleKey(taskId, userId, globalLimit, userLimit);
    }

    private Long tryAcquireSingleKey(Long taskId, Long userId, int globalLimit, int userLimit) {
        RLock lock = acquireCoordinationLock();
        if (lock == null) {
            return null;
        }
        String member = String.valueOf(taskId);
        String userKey = TaskQueueKeys.userOccKey(userId);
        try {
            long now = System.currentTimeMillis();
            Long globalCount = prepareAndCount(TaskQueueKeys.OCC_GLOBAL, member, now);
            Long userCount = prepareAndCount(userKey, member, now);
            if (globalCount == null || userCount == null) {
                return null;
            }
            if (globalCount >= globalLimit) {
                return -1L;
            }
            if (userCount >= userLimit) {
                return -2L;
            }

            double expiresAt = now + SLOT_OCCUPANCY_TTL_MS;
            stringRedisTemplate.opsForZSet().add(TaskQueueKeys.OCC_GLOBAL, member, expiresAt);
            stringRedisTemplate.opsForZSet().add(userKey, member, expiresAt);
            return 1L;
        } catch (Exception e) {
            cleanupPartialOccupancy(member, userKey);
            log.error(Messages.get("log.application_core.rps.queue.task_slot_manager.3", taskId), e);
            return null;
        } finally {
            releaseCoordinationLock(lock);
        }
    }

    public void renewOccupancy(Long taskId, Long userId) {
        if (taskId == null) {
            return;
        }
        if (!singleKeyMode.get()) {
            try {
                List<String> keys = Arrays.asList(TaskQueueKeys.OCC_GLOBAL, TaskQueueKeys.userOccKey(userId));
                long score = System.currentTimeMillis() + SLOT_OCCUPANCY_TTL_MS;
                stringRedisTemplate.execute(RENEW_SCRIPT, keys, String.valueOf(taskId), String.valueOf(score));
                return;
            } catch (Exception e) {
                if (!isCrossSlotError(e)) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.4", taskId), e);
                    return;
                }
                singleKeyMode.set(true);
            }
        }

        RLock lock = acquireCoordinationLock();
        if (lock == null) {
            return;
        }
        try {
            String member = String.valueOf(taskId);
            String score = String.valueOf(System.currentTimeMillis() + SLOT_OCCUPANCY_TTL_MS);
            stringRedisTemplate.execute(
                    RENEW_ONE_SCRIPT, Collections.singletonList(TaskQueueKeys.OCC_GLOBAL), member, score);
            stringRedisTemplate.execute(
                    RENEW_ONE_SCRIPT, Collections.singletonList(TaskQueueKeys.userOccKey(userId)), member, score);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.5", taskId), e);
        } finally {
            releaseCoordinationLock(lock);
        }
    }

    public void release(Long taskId, Long userId) {
        if (!singleKeyMode.get()) {
            try {
                List<String> keys = Arrays.asList(TaskQueueKeys.OCC_GLOBAL, TaskQueueKeys.userOccKey(userId));
                stringRedisTemplate.execute(RELEASE_SCRIPT, keys, String.valueOf(taskId));
                return;
            } catch (Exception e) {
                if (!isCrossSlotError(e)) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.6", taskId), e);
                    return;
                }
                singleKeyMode.set(true);
            }
        }

        RLock lock = acquireCoordinationLock();
        if (lock == null) {
            return;
        }
        try {
            String member = String.valueOf(taskId);
            stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.OCC_GLOBAL, member);
            stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.userOccKey(userId), member);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.7", taskId), e);
        } finally {
            releaseCoordinationLock(lock);
        }
    }

    public long getGlobalOccupied() {
        return evictExpiredThenCount(TaskQueueKeys.OCC_GLOBAL);
    }

    public long getUserOccupied(Long userId) {
        return evictExpiredThenCount(TaskQueueKeys.userOccKey(userId));
    }

    private long evictExpiredThenCount(String key) {
        try {
            Long n = stringRedisTemplate.execute(
                    EVICT_AND_COUNT_SCRIPT,
                    java.util.Collections.singletonList(key),
                    String.valueOf(System.currentTimeMillis()));
            return n == null ? 0L : n;
        } catch (Exception e) {
            log.debug(Messages.get("log.application_core.rps.queue.task_slot_manager.8", key, e.getMessage()));
            Long n = stringRedisTemplate.opsForZSet().zCard(key);
            return n == null ? 0L : n;
        }
    }

    private Long prepareAndCount(String key, String member, long now) {
        return stringRedisTemplate.execute(
                PREPARE_AND_COUNT_SCRIPT, Collections.singletonList(key), member, String.valueOf(now));
    }

    private void cleanupPartialOccupancy(String member, String userKey) {
        try {
            stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.OCC_GLOBAL, member);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.9", member), e);
        }
        try {
            stringRedisTemplate.opsForZSet().remove(userKey, member);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.10", member), e);
        }
    }

    private RLock acquireCoordinationLock() {
        RLock lock = redissonClient.getLock(SLOT_COORDINATION_LOCK);
        try {
            return lock.tryLock() ? lock : null;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_slot_manager.11"), e);
            return null;
        }
    }

    private void releaseCoordinationLock(RLock lock) {
        if (lock == null) {
            return;
        }
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            log.debug(Messages.get("log.application_core.rps.queue.task_slot_manager.12", e.getMessage()));
        }
    }

    private boolean isCrossSlotError(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < 12; depth++) {
            String message = current.getMessage();
            if (message != null) {
                String upper = message.toUpperCase(java.util.Locale.ROOT);
                if (upper.contains("CROSSSLOT") || upper.contains("SAME SLOT")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    public Set<String> getGlobalOccupants() {
        return stringRedisTemplate.opsForZSet().range(TaskQueueKeys.OCC_GLOBAL, 0, -1);
    }
}
