package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskConcurrencyConfig {
    private static final String CONFIG_CATEGORY = "taskq";
    private static final String CFG_GLOBAL_LIMIT = "taskq_concurrent_limit_global";
    private static final String CFG_USER_LIMIT = "taskq_concurrent_limit_user";
    private static final String CFG_USER_LIMIT_PREFIX = "taskq_concurrent_limit_user_";

    private static final int DEFAULT_GLOBAL_LIMIT = 10;
    private static final int DEFAULT_USER_LIMIT = 2;

    private static final long CACHE_TTL_MS = 5000L;

    private final IRightHandConfigService rightHandConfigService;

    private volatile long cfgCacheTime = 0L;
    private volatile int cachedGlobalLimit = DEFAULT_GLOBAL_LIMIT;
    private volatile int cachedUserLimit = DEFAULT_USER_LIMIT;

    private final Map<Long, long[]> userLimitOverrideCache = new ConcurrentHashMap<>();

    public int getGlobalLimit() {
        refreshBaseConfig();
        return cachedGlobalLimit;
    }

    public int getUserLimit(Long userId) {
        refreshBaseConfig();
        if (Objects.isNull(userId)) {
            return cachedUserLimit;
        }
        long[] cached = userLimitOverrideCache.get(userId);
        long now = System.currentTimeMillis();
        if (cached != null && cached[1] > now) {
            return cached[0] > 0 ? (int) cached[0] : cachedUserLimit;
        }
        int override = readConfigInt(CFG_USER_LIMIT_PREFIX + userId, -1);
        userLimitOverrideCache.put(userId, new long[] {override, now + CACHE_TTL_MS});
        return override > 0 ? override : cachedUserLimit;
    }

    private void refreshBaseConfig() {
        long now = System.currentTimeMillis();
        if (now - cfgCacheTime < CACHE_TTL_MS) {
            return;
        }
        cachedGlobalLimit = readConfigInt(CFG_GLOBAL_LIMIT, DEFAULT_GLOBAL_LIMIT);
        cachedUserLimit = readConfigInt(CFG_USER_LIMIT, DEFAULT_USER_LIMIT);
        cfgCacheTime = now;
    }

    private int readConfigInt(String configName, int defaultValue) {
        try {
            LambdaQueryWrapper<RightHandConfig> wrapper = Wrappers.lambdaQuery();
            wrapper.eq(RightHandConfig::getCategory, CONFIG_CATEGORY);
            wrapper.eq(RightHandConfig::getConfigName, configName);
            wrapper.select(RightHandConfig::getConfigValue);
            wrapper.last("LIMIT 1");
            RightHandConfig cfg =
                    rightHandConfigService.list(wrapper).stream().findFirst().orElse(null);
            if (cfg != null && StrUtil.isNotBlank(cfg.getConfigValue())) {
                int v = Integer.parseInt(cfg.getConfigValue().trim());
                return v > 0 ? v : defaultValue;
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.queue.task_concurrency_config.1",
                    configName,
                    defaultValue,
                    e.getMessage()));
        }
        return defaultValue;
    }
}
