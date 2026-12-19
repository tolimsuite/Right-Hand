package cn.tolim.righthand.communal.core.redis;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.BoundSetOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@SuppressWarnings(value = {"unchecked", "rawtypes"})
@Component
public class RedisCache {
    private static final DefaultRedisScript<Long> COMPARE_AND_DELETE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private static final DefaultRedisScript<Long> COMPARE_AND_EXPIRE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('expire', KEYS[1], ARGV[2]) else return 0 end",
            Long.class);

    private static final DefaultRedisScript<Long> COMPARE_AND_SET_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then redis.call('set', KEYS[1], ARGV[2], 'EX', ARGV[3]); return 1 else return 0 end",
            Long.class);

    @Autowired
    public RedisTemplate redisTemplate;

    public <T> void setCacheObject(final String key, final T value) {
        redisTemplate.opsForValue().set(key, value);
    }

    public <T> void setCacheObject(final String key, final T value, final Integer timeout, final TimeUnit timeUnit) {
        redisTemplate.opsForValue().set(key, value, timeout, timeUnit);
    }

    public <T> boolean setCacheObjectIfAbsent(
            final String key, final T value, final long timeout, final TimeUnit timeUnit) {
        Boolean success = redisTemplate.opsForValue().setIfAbsent(key, value, timeout, timeUnit);
        return Boolean.TRUE.equals(success);
    }

    public boolean expire(final String key, final long timeout) {
        return expire(key, timeout, TimeUnit.SECONDS);
    }

    public boolean expire(final String key, final long timeout, final TimeUnit unit) {
        return redisTemplate.expire(key, timeout, unit);
    }

    public long getExpire(final String key) {
        try {
            Long v = redisTemplate.getExpire(key);
            return v == null ? -2L : v;
        } catch (Exception e) {
            return -2L;
        }
    }

    public Boolean hasKey(String key) {
        try {
            Boolean v = redisTemplate.hasKey(key);
            return Boolean.TRUE.equals(v);
        } catch (Exception e) {
            return Boolean.FALSE;
        }
    }

    public <T> T getCacheObject(final String key) {
        ValueOperations<String, T> operation = redisTemplate.opsForValue();
        return operation.get(key);
    }

    public <T> T getCacheObject(final String key, final Class<T> clazz) {
        Object value = redisTemplate.opsForValue().get(key);
        if (value == null) {
            return null;
        }
        if (clazz.isInstance(value)) {
            return clazz.cast(value);
        }
        return com.alibaba.fastjson2.JSON.to(clazz, value);
    }

    public boolean deleteObject(final String key) {
        return redisTemplate.delete(key);
    }

    public boolean deleteObjectIfValueEquals(final String key, final Object expectedValue) {
        Long deleted = (Long) redisTemplate.execute(COMPARE_AND_DELETE_SCRIPT, List.of(key), expectedValue);
        return deleted != null && deleted > 0;
    }

    public void publishString(final String channel, final String payload) {
        redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Object>) connection -> {
            connection.publish(
                    channel.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return null;
        });
    }

    public boolean expireIfValueEquals(final String key, final Object expectedValue, final long timeoutSeconds) {
        int redisTimeout = Math.toIntExact(timeoutSeconds);
        Long updated =
                (Long) redisTemplate.execute(COMPARE_AND_EXPIRE_SCRIPT, List.of(key), expectedValue, redisTimeout);
        return updated != null && updated > 0;
    }

    public boolean compareAndSetCacheObject(
            final String key, final Object expectedValue, final Object newValue, final long timeoutSeconds) {
        int redisTimeout = Math.toIntExact(timeoutSeconds);
        Long updated = (Long)
                redisTemplate.execute(COMPARE_AND_SET_SCRIPT, List.of(key), expectedValue, newValue, redisTimeout);
        return updated != null && updated > 0;
    }

    public boolean deleteObject(final Collection collection) {
        return redisTemplate.delete(collection) > 0;
    }

    public <T> long setCacheList(final String key, final List<T> dataList) {
        Long count = redisTemplate.opsForList().rightPushAll(key, dataList);
        return count == null ? 0 : count;
    }

    public <T> List<T> getCacheList(final String key) {
        return redisTemplate.opsForList().range(key, 0, -1);
    }

    public <T> BoundSetOperations<String, T> setCacheSet(final String key, final Set<T> dataSet) {
        BoundSetOperations<String, T> setOperation = redisTemplate.boundSetOps(key);
        Iterator<T> it = dataSet.iterator();
        while (it.hasNext()) {
            setOperation.add(it.next());
        }
        return setOperation;
    }

    public <T> Set<T> getCacheSet(final String key) {
        return redisTemplate.opsForSet().members(key);
    }

    public <T> void setCacheMap(final String key, final Map<String, T> dataMap) {
        if (dataMap != null) {
            redisTemplate.opsForHash().putAll(key, dataMap);
        }
    }

    public <T> Map<String, T> getCacheMap(final String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    public <T> void setCacheMapValue(final String key, final String hKey, final T value) {
        redisTemplate.opsForHash().put(key, hKey, value);
    }

    public <T> T getCacheMapValue(final String key, final String hKey) {
        HashOperations<String, String, T> opsForHash = redisTemplate.opsForHash();
        return opsForHash.get(key, hKey);
    }

    public <T> List<T> getMultiCacheMapValue(final String key, final Collection<Object> hKeys) {
        return redisTemplate.opsForHash().multiGet(key, hKeys);
    }

    public boolean deleteCacheMapValue(final String key, final String hKey) {
        return redisTemplate.opsForHash().delete(key, hKey) > 0;
    }

    public Collection<String> keys(final String pattern) {
        return redisTemplate.keys(pattern);
    }

    public Collection<String> scanKeys(final String pattern) {
        Set<String> result = new java.util.LinkedHashSet<>();
        org.springframework.data.redis.core.ScanOptions options =
                org.springframework.data.redis.core.ScanOptions.scanOptions()
                        .match(pattern)
                        .count(500)
                        .build();
        try (org.springframework.data.redis.core.Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                result.add(cursor.next());
            }
        }
        return result;
    }

    public Collection<String> scanKeys(final String pattern, final int limit) {
        Set<String> result = new java.util.LinkedHashSet<>();
        int safeLimit = Math.max(1, limit);
        org.springframework.data.redis.core.ScanOptions options =
                org.springframework.data.redis.core.ScanOptions.scanOptions()
                        .match(pattern)
                        .count(Math.min(500, safeLimit))
                        .build();
        try (org.springframework.data.redis.core.Cursor<String> cursor = redisTemplate.scan(options)) {
            while (cursor.hasNext() && result.size() < safeLimit) {
                result.add(cursor.next());
            }
        }
        return result;
    }
}
