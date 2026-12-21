package cn.tolim.righthand.application.core.rps.helper;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Collections;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class ProjectGenerateLockGuard {
    private static final long STALE_GRACE_MS = 60L * 1000L;

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_QUEUED = "QUEUED";
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String DEL_FLAG_NORMAL = "0";

    private static final DefaultRedisScript<Long> CAS_DEL_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    public static final class AcquireResult {
        private final boolean acquired;
        private final String token;

        private AcquireResult(boolean acquired, String token) {
            this.acquired = acquired;
            this.token = token;
        }

        public boolean isAcquired() {
            return acquired;
        }

        public String getToken() {
            return token;
        }

        static AcquireResult success(String token) {
            return new AcquireResult(true, token);
        }

        static AcquireResult busy() {
            return new AcquireResult(false, null);
        }
    }

    public AcquireResult tryAcquireWithStaleClean(
            String lockKey, long ttlSeconds, String taskType, Long projectId, Long episodeId) {
        String lockToken = System.currentTimeMillis() + ":" + IdUtil.fastSimpleUUID();
        Boolean locked =
                redisCache.redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, ttlSeconds, TimeUnit.SECONDS);
        if (Boolean.TRUE.equals(locked)) {
            return AcquireResult.success(lockToken);
        }

        if (hasActiveTaskInDb(taskType, projectId, episodeId)) {
            log.info(Messages.get(
                    "log.application_core.rps.helper.project_generate_lock_guard.1",
                    lockKey,
                    taskType,
                    projectId,
                    episodeId));
            return AcquireResult.busy();
        }

        Object existing = redisCache.getCacheObject(lockKey);
        if (Objects.isNull(existing)) {
            Boolean reLockedAfterExpire = redisCache
                    .redisTemplate
                    .opsForValue()
                    .setIfAbsent(lockKey, lockToken, ttlSeconds, TimeUnit.SECONDS);
            if (!Boolean.TRUE.equals(reLockedAfterExpire)) {
                log.info(Messages.get("log.application_core.rps.helper.project_generate_lock_guard.2", lockKey));
                return AcquireResult.busy();
            }
            return AcquireResult.success(lockToken);
        }

        String existingToken = String.valueOf(existing);
        if (!isStaleByAge(existingToken)) {
            log.info(Messages.get(
                    "log.application_core.rps.helper.project_generate_lock_guard.3", lockKey, projectId, episodeId));
            return AcquireResult.busy();
        }

        log.warn(Messages.get("log.application_core.rps.helper.project_generate_lock_guard.4", lockKey, taskType));
        if (!casDeleteIfMatch(lockKey, existingToken)) {
            log.info(Messages.get("log.application_core.rps.helper.project_generate_lock_guard.5", lockKey));
            return AcquireResult.busy();
        }

        Boolean reLocked =
                redisCache.redisTemplate.opsForValue().setIfAbsent(lockKey, lockToken, ttlSeconds, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(reLocked)) {
            log.info(Messages.get("log.application_core.rps.helper.project_generate_lock_guard.6", lockKey));
            return AcquireResult.busy();
        }
        return AcquireResult.success(lockToken);
    }

    private boolean hasActiveTaskInDb(String taskType, Long projectId, Long episodeId) {
        try {
            return extractTaskService.count(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .eq(RightHandExtractTask::getProjectId, projectId)
                            .eq(RightHandExtractTask::getEpisodeId, episodeId)
                            .eq(RightHandExtractTask::getTaskType, taskType)
                            .in(RightHandExtractTask::getStatus, STATUS_PENDING, STATUS_QUEUED, STATUS_PROCESSING)
                            .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL))
                    > 0;
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.rps.helper.project_generate_lock_guard.7",
                            taskType,
                            projectId,
                            episodeId),
                    e);
            return true;
        }
    }

    private boolean isStaleByAge(String tokenWithTs) {
        if (StrUtil.isBlank(tokenWithTs)) {
            return true;
        }
        try {
            int separator = tokenWithTs.indexOf(':');
            String timestamp = separator >= 0 ? tokenWithTs.substring(0, separator) : tokenWithTs;
            long acquiredAt = Long.parseLong(timestamp);
            return System.currentTimeMillis() - acquiredAt > STALE_GRACE_MS;
        } catch (NumberFormatException ignored) {
            return true;
        }
    }

    @SuppressWarnings("unchecked")
    private boolean casDeleteIfMatch(String key, String existingToken) {
        if (StrUtil.isBlank(existingToken)) {
            return false;
        }
        try {
            Object ret =
                    redisCache.redisTemplate.execute(CAS_DEL_SCRIPT, Collections.singletonList(key), existingToken);
            return Objects.nonNull(ret) && ((Number) ret).longValue() > 0L;
        } catch (Exception e) {
            log.warn(
                    Messages.get("log.application_core.rps.helper.project_generate_lock_guard.8", key, e.getMessage()));
            return false;
        }
    }

    public void releaseIfMatch(String lockKey, String token) {
        if (StrUtil.isBlank(lockKey)) {
            return;
        }
        if (StrUtil.isBlank(token)) {
            log.warn(Messages.get("log.application_core.rps.helper.project_generate_lock_guard.9", lockKey));
            return;
        }
        casDeleteIfMatch(lockKey, token);
    }
}
