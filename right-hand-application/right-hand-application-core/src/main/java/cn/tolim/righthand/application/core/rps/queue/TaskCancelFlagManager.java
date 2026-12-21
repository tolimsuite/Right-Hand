package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class TaskCancelFlagManager {
    public static final String CANCEL_FLAG_PREFIX = "asset:extract:cancel:";
    public static final long CANCEL_FLAG_TTL_SECONDS = 6L * 60L * 60L;

    @Resource
    private RedisCache redisCache;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final DefaultRedisScript<Long> CLEAR_IF_CYCLE_MATCHES = new DefaultRedisScript<>(
            "local v=redis.call('GET', KEYS[1]); "
                    + "if v==ARGV[1] or v=='1' or v=='\"1\"' then return redis.call('DEL', KEYS[1]) end; return 0",
            Long.class);

    public boolean isCancelled(Long taskId) {
        if (Objects.isNull(taskId)) {
            return false;
        }
        return redisCache.hasKey(CANCEL_FLAG_PREFIX + taskId);
    }

    public void setCancelled(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        redisCache.setCacheObject(CANCEL_FLAG_PREFIX + taskId, "1", (int) CANCEL_FLAG_TTL_SECONDS, TimeUnit.SECONDS);
    }

    public void setCancelled(Long taskId, String dispatchToken) {
        if (Objects.isNull(taskId) || dispatchToken == null || dispatchToken.isBlank()) {
            return;
        }
        stringRedisTemplate
                .opsForValue()
                .set(CANCEL_FLAG_PREFIX + taskId, dispatchToken, CANCEL_FLAG_TTL_SECONDS, TimeUnit.SECONDS);
    }

    public void clearCancelled(Long taskId, String dispatchToken) {
        if (Objects.isNull(taskId) || dispatchToken == null || dispatchToken.isBlank()) {
            return;
        }
        try {
            stringRedisTemplate.execute(
                    CLEAR_IF_CYCLE_MATCHES, java.util.List.of(CANCEL_FLAG_PREFIX + taskId), dispatchToken);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_cancel_flag_manager.1", taskId), e);
        }
    }
}
