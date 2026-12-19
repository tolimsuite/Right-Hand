package cn.tolim.righthand.communal.integration.wxlogin.config;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.wxlogin.properties.WxLoginProperties;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class WxLoginConfigManager {

    private final ConfigService configService;

    private static final String CONFIG_CATEGORY = "wxLogin";

    @Getter
    private final Map<String, String> configCache = new HashMap<>();

    @Getter
    private WxLoginProperties currentProperties;

    private volatile boolean initialized = false;

    public void init() {
        if (!initialized) {
            refresh();
        }
    }

    public void refresh() {
        log.info("刷新微信公众号登录配置...");

        Map<String, String> allConfig = configService.getConfigValues(CONFIG_CATEGORY);
        configCache.clear();
        if (allConfig != null) {
            configCache.putAll(allConfig);
        }

        currentProperties = buildWxLoginProperties();

        initialized = true;
        log.info(
                "微信公众号登录配置刷新完成: enabled={}, appId={}",
                currentProperties.getEnabled(),
                maskAppId(currentProperties.getAppId()));
    }

    public WxLoginProperties getWxLoginProperties() {
        init();
        return currentProperties;
    }

    public boolean isEnabled() {
        init();
        return Boolean.TRUE.equals(currentProperties.getEnabled());
    }

    public String getAppId() {
        init();
        return currentProperties.getAppId();
    }

    public String getSecret() {
        init();
        return currentProperties.getSecret();
    }

    public String getToken() {
        init();
        return currentProperties.getToken();
    }

    public String getEncodingAesKey() {
        init();
        return currentProperties.getEncodingAesKey();
    }

    public String getSubscribeReplyContent() {
        init();
        return currentProperties.getSubscribeReplyContent();
    }

    public Map<String, String> getCurrentConfig() {
        init();
        Map<String, String> result = new HashMap<>(configCache);
        maskConfigValue(result, "wxLoginSecret");
        maskConfigValue(result, "wxLoginEncodingAESKey");
        maskConfigValue(result, "encodingAESKey");
        return result;
    }

    private String getCacheValue(String key, String defaultValue) {
        String value = configCache.get(key);
        return value != null ? value : defaultValue;
    }

    private int getCacheInt(String key, int defaultValue) {
        String value = configCache.get(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    private boolean getCacheBoolean(String key, boolean defaultValue) {
        String value = configCache.get(key);
        if (value == null || value.isEmpty()) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    private WxLoginProperties buildWxLoginProperties() {
        WxLoginProperties properties = new WxLoginProperties();
        properties.setEnabled(getCacheBoolean("enabled", false));
        properties.setAppId(getCacheValue("wxLoginAppId", ""));
        properties.setSecret(getCacheValue("wxLoginSecret", ""));
        properties.setToken(getCacheValue("wxLoginToken", "right-hand"));
        properties.setEncodingAesKey(getCacheValue("wxLoginEncodingAESKey", getCacheValue("encodingAESKey", "")));
        properties.setSubscribeReplyContent(getCacheValue("wxLoginSubscribeReply", ""));
        properties.setQrcodeExpireSeconds(getCacheInt("qrcodeExpireSeconds", 300));
        return properties;
    }

    private void maskConfigValue(Map<String, String> config, String key) {
        String value = config.get(key);
        if (value == null || value.isEmpty()) {
            return;
        }
        if (value.length() > 8) {
            config.put(key, value.substring(0, 4) + "****" + value.substring(value.length() - 4));
            return;
        }
        config.put(key, "****");
    }

    private String maskAppId(String appId) {
        if (appId == null || appId.length() <= 8) {
            return appId;
        }
        return appId.substring(0, 4) + "****" + appId.substring(appId.length() - 4);
    }
}
