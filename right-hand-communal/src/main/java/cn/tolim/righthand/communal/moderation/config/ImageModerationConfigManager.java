package cn.tolim.righthand.communal.moderation.config;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.moderation.properties.ImageModerationProperties;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ImageModerationConfigManager {
    private static final String CATEGORY = "image_moderation";

    private static final long CACHE_TTL_MS = 5000L;

    private final ConfigService configService;

    private volatile ImageModerationProperties cachedProperties;

    private volatile Map<String, String> cachedRaw = new HashMap<>();

    private volatile long lastLoadTime = 0L;

    public ImageModerationProperties getProperties() {
        long now = System.currentTimeMillis();
        if (Objects.nonNull(cachedProperties) && (now - lastLoadTime) < CACHE_TTL_MS) {
            return cachedProperties;
        }
        synchronized (this) {
            if (Objects.nonNull(cachedProperties) && (System.currentTimeMillis() - lastLoadTime) < CACHE_TTL_MS) {
                return cachedProperties;
            }
            load();
            return cachedProperties;
        }
    }

    public Map<String, String> getCurrentConfig() {
        getProperties();
        Map<String, String> result = new HashMap<>(cachedRaw);
        desensitize(result, "tencentSecretKey");
        return result;
    }

    private void load() {
        Map<String, String> raw = new HashMap<>();
        try {
            Map<String, String> allConfig = configService.getConfigValues(CATEGORY);
            if (!CollectionUtil.isEmpty(allConfig)) {
                raw.putAll(allConfig);
            }
        } catch (Exception e) {
            log.error(
                    Messages.get("log.communal.moderation.config.image_moderation_config_manager.1", e.getMessage()),
                    e);
        }

        ImageModerationProperties properties = buildProperties(raw);
        this.cachedRaw = raw;
        this.cachedProperties = properties;
        this.lastLoadTime = System.currentTimeMillis();
    }

    private ImageModerationProperties buildProperties(Map<String, String> raw) {
        ImageModerationProperties properties = new ImageModerationProperties();
        properties.setEnabled(getBoolean(raw, "enabled", false));
        properties.setProvider(getString(raw, "provider", "tencent"));
        properties.setTencentRegion(getString(raw, "tencentRegion", "ap-shanghai"));
        properties.setTencentSecretId(getString(raw, "tencentSecretId", ""));
        properties.setTencentSecretKey(getString(raw, "tencentSecretKey", ""));
        properties.setPrioritizeFileUrl(getBoolean(raw, "prioritizeFileUrl", true));
        properties.setModerationStage(getString(raw, "moderationStage", "AFTER_UPLOAD"));
        properties.setBlockOnSuggestionReview(getBoolean(raw, "blockOnSuggestionReview", true));
        properties.setFailOpenOnError(getBoolean(raw, "failOpenOnError", true));
        properties.setLogPassed(getBoolean(raw, "logPassed", false));
        properties.setLogRetentionDays(getInt(raw, "logRetentionDays", 90));
        return properties;
    }

    private String getString(Map<String, String> raw, String key, String defaultValue) {
        String value = raw.get(key);
        return StrUtil.isBlank(value) ? defaultValue : value.trim();
    }

    private boolean getBoolean(Map<String, String> raw, String key, boolean defaultValue) {
        String value = raw.get(key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value.trim());
    }

    private int getInt(Map<String, String> raw, String key, int defaultValue) {
        String value = raw.get(key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            log.warn(Messages.get(
                    "log.communal.moderation.config.image_moderation_config_manager.2", key, value, defaultValue));
            return defaultValue;
        }
    }

    private void desensitize(Map<String, String> map, String key) {
        String value = map.get(key);
        if (StrUtil.isNotBlank(value) && value.length() > 4) {
            map.put(key, value.substring(0, 2) + "****" + value.substring(value.length() - 2));
        } else if (StrUtil.isNotBlank(value)) {
            map.put(key, "****");
        }
    }
}
