package cn.tolim.righthand.application.core.auth.policy;

import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class OnlineSessionPolicy {

    private static final String CATEGORY = "login_policy";
    private static final String KEY_ALLOW_MULTI = "allow_multi_online";
    private static final String KEY_MAX_COUNT = "max_online_count";

    @Resource
    private RedisCache redisCache;

    @Resource
    private IRightHandConfigService rightHandConfigService;

    public void enforce(Long userId, String currentToken) {
        if (Objects.isNull(userId)) {
            return;
        }
        try {
            boolean allowMulti = readBool(KEY_ALLOW_MULTI, true);
            int effectiveMax = allowMulti ? Math.max(readInt(KEY_MAX_COUNT, 1), 1) : 1;

            Collection<String> keys = redisCache.scanKeys(CacheConstants.LOGIN_TOKEN_KEY + "*");
            if (Objects.isNull(keys) || keys.isEmpty()) {
                return;
            }
            List<Session> sessions = new ArrayList<>();
            for (String key : keys) {
                LoginUser lu = redisCache.getCacheObject(key);
                if (Objects.nonNull(lu) && Objects.equals(userId, lu.getUserId())) {
                    sessions.add(new Session(key, lu.getLoginTime()));
                }
            }
            if (sessions.size() <= effectiveMax) {
                return;
            }
            sessions.sort(Comparator.comparingLong((Session s) -> s.loginTime).reversed());
            String currentKey = CacheConstants.LOGIN_TOKEN_KEY + currentToken;
            int kept = 0;
            int removed = 0;
            for (Session s : sessions) {
                if (Objects.equals(currentKey, s.key)) {
                    continue;
                }
                if (kept < effectiveMax - 1) {
                    kept++;
                    continue;
                }
                redisCache.deleteObject(s.key);
                removed++;
            }
            if (removed > 0) {
                log.info(Messages.get(
                        "log.application_core.auth.policy.online_session_policy.1",
                        userId,
                        allowMulti,
                        effectiveMax,
                        removed));
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.auth.policy.online_session_policy.2", userId, e.getMessage()));
        }
    }

    public int enforceAll() {
        try {
            boolean allowMulti = readBool(KEY_ALLOW_MULTI, true);
            int effectiveMax = allowMulti ? Math.max(readInt(KEY_MAX_COUNT, 1), 1) : 1;

            Collection<String> keys = redisCache.scanKeys(CacheConstants.LOGIN_TOKEN_KEY + "*");
            if (Objects.isNull(keys) || keys.isEmpty()) {
                return 0;
            }
            Map<Long, List<Session>> userSessions = new HashMap<>();
            for (String key : keys) {
                LoginUser lu;
                try {
                    lu = redisCache.getCacheObject(key, LoginUser.class);
                } catch (Exception e) {
                    log.warn(Messages.get(
                            "log.application_core.auth.policy.online_session_policy.3", key, e.getMessage()));
                    continue;
                }
                if (Objects.isNull(lu) || Objects.isNull(lu.getUserId())) {
                    continue;
                }
                userSessions
                        .computeIfAbsent(lu.getUserId(), k -> new ArrayList<>())
                        .add(new Session(key, lu.getLoginTime()));
            }
            int removedTotal = 0;
            for (List<Session> sessions : userSessions.values()) {
                if (sessions.size() <= effectiveMax) {
                    continue;
                }
                sessions.sort(
                        Comparator.comparingLong((Session s) -> s.loginTime).reversed());
                for (int i = effectiveMax; i < sessions.size(); i++) {
                    redisCache.deleteObject(sessions.get(i).key);
                    removedTotal++;
                }
            }
            if (removedTotal > 0) {
                log.info(Messages.get(
                        "log.application_core.auth.policy.online_session_policy.4",
                        allowMulti,
                        effectiveMax,
                        removedTotal));
            }
            return removedTotal;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.auth.policy.online_session_policy.5", e.getMessage()));
            return 0;
        }
    }

    private boolean readBool(String key, boolean defVal) {
        String v = readRaw(key);
        if (v == null) {
            return defVal;
        }
        return "true".equalsIgnoreCase(v) || "Y".equalsIgnoreCase(v) || "1".equals(v);
    }

    private int readInt(String key, int defVal) {
        String v = readRaw(key);
        if (v == null) {
            return defVal;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return defVal;
        }
    }

    private String readRaw(String key) {
        try {
            return rightHandConfigService.getConfigValue(CATEGORY, key);
        } catch (Exception e) {
            return null;
        }
    }

    private static final class Session {
        final String key;
        final long loginTime;

        Session(String key, long loginTime) {
            this.key = key;
            this.loginTime = loginTime;
        }
    }
}
