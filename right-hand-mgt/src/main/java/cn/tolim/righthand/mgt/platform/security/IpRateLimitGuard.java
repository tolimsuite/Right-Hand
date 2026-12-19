package cn.tolim.righthand.mgt.platform.security;

import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.ip.IpUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class IpRateLimitGuard {

    private static final String KEY_PREFIX = "rate_limit:";

    @Autowired
    private RedisCache redisCache;

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    public boolean allowByConfig(String bucket, String category, String configKey, int defaultMax) {
        int max = readMax(category, configKey, defaultMax);
        if (max <= 0) {
            return true;
        }
        return allow(bucket, max, 60);
    }

    private int readMax(String category, String configKey, int defaultMax) {
        try {
            String v = rightHandConfigService.getConfigValue(category, configKey);
            if (v == null || v.trim().isEmpty()) {
                return defaultMax;
            }
            return Integer.parseInt(v.trim());
        } catch (Exception e) {
            return defaultMax;
        }
    }

    public boolean allow(String bucket, int maxCount, int windowSeconds) {
        String ip = safeIp();
        String key = KEY_PREFIX + bucket + ":" + ip;
        try {
            Long count = redisCache.redisTemplate.opsForValue().increment(key);
            if (count == null) {
                return true;
            }
            if (count == 1L) {
                redisCache.expire(key, windowSeconds);
            }
            return count <= maxCount;
        } catch (Exception e) {
            return true;
        }
    }

    private String safeIp() {
        try {
            String ip = IpUtils.getIpAddr();
            return ip == null || ip.isEmpty() ? "unknown" : ip;
        } catch (Exception e) {
            return "unknown";
        }
    }
}
