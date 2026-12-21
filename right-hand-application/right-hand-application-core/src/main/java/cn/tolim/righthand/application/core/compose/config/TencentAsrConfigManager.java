package cn.tolim.righthand.application.core.compose.config;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TencentAsrConfigManager {

    public static final String CATEGORY = "tencent_asr";

    private static final int MIN_SENTENCE_LENGTH = 6;
    private static final int MAX_SENTENCE_LENGTH = 40;
    private static final int MIN_TIMEOUT_SECONDS = 30;
    private static final int MAX_TIMEOUT_SECONDS = 600;
    private static final int MIN_ATTEMPTS = 1;
    private static final int MAX_ATTEMPTS = 3;

    private final ConfigService configService;

    @Getter
    private final Map<String, String> configCache = new HashMap<>();

    private volatile TencentAsrProperties currentProperties;
    private volatile boolean initialized;

    public void init() {
        if (!initialized) {
            synchronized (this) {
                if (!initialized) {
                    refresh();
                }
            }
        }
    }

    public synchronized void refresh() {
        log.info(Messages.get("log.application_core.compose.config.tencent_asr_config_manager.1"));
        Map<String, String> allConfig = null;
        try {
            allConfig = configService.getConfigValues(CATEGORY);
        } catch (Exception ex) {
            log.warn(Messages.get("log.application_core.compose.config.tencent_asr_config_manager.2", CATEGORY));
        }
        configCache.clear();
        if (CollectionUtil.isNotEmpty(allConfig)) {
            configCache.putAll(allConfig);
        }
        currentProperties = buildProperties();
        initialized = true;
        log.info(Messages.get(
                "log.application_core.compose.config.tencent_asr_config_manager.3",
                currentProperties.getEnabled(),
                isConfiguredInternal(currentProperties)));
    }

    public TencentAsrProperties getProperties() {
        init();
        return currentProperties;
    }

    public boolean isEnabled() {
        return Boolean.TRUE.equals(getProperties().getEnabled());
    }

    public boolean isConfigured() {
        return isConfiguredInternal(getProperties());
    }

    private boolean isConfiguredInternal(TencentAsrProperties properties) {
        return Boolean.TRUE.equals(properties.getEnabled())
                && StrUtil.isNotBlank(properties.getSecretId())
                && StrUtil.isNotBlank(properties.getSecretKey());
    }

    private TencentAsrProperties buildProperties() {
        TencentAsrProperties properties = new TencentAsrProperties();
        properties.setEnabled(getBoolean("enabled", false));
        properties.setSecretId(getString("secretId", ""));
        properties.setSecretKey(getString("secretKey", ""));
        properties.setRegion(getString("region", "ap-guangzhou"));
        properties.setEngineModelType(getString("engineModelType", "16k_zh_en_2.0"));
        properties.setSentenceMaxLength(
                limit(getInt("sentenceMaxLength", 10), MIN_SENTENCE_LENGTH, MAX_SENTENCE_LENGTH));
        properties.setSpeakerDiarization(limit(getInt("speakerDiarization", 0), 0, 1));
        properties.setHotwordId(getString("hotwordId", ""));
        properties.setHotwordList(getString("hotwordList", ""));
        properties.setTimeoutSeconds(limit(getInt("timeoutSeconds", 180), MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS));
        properties.setMaxAttempts(limit(getInt("maxAttempts", 2), MIN_ATTEMPTS, MAX_ATTEMPTS));
        return properties;
    }

    private String getString(String key, String defaultValue) {
        String value = configCache.get(key);
        return StrUtil.isBlank(value) ? defaultValue : value.trim();
    }

    private boolean getBoolean(String key, boolean defaultValue) {
        String value = configCache.get(key);
        return StrUtil.isBlank(value) ? defaultValue : Boolean.parseBoolean(value.trim());
    }

    private int getInt(String key, int defaultValue) {
        String value = configCache.get(key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            log.warn(Messages.get("log.application_core.compose.config.tencent_asr_config_manager.4", key, value));
            return defaultValue;
        }
    }

    private int limit(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
