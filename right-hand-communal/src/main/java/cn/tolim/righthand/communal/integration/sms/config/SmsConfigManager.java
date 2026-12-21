package cn.tolim.righthand.communal.integration.sms.config;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.sms.config.properties.SmsProperties;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SmsConfigManager {

    private final ConfigService configService;

    @Getter
    private final Map<String, String> configCache = new ConcurrentHashMap<>();

    @Getter
    private volatile SmsProperties currentProperties;

    @Getter
    private volatile String currentProviderType;

    private volatile boolean initialized = false;

    public void init() {
        if (!initialized) {
            refresh();
        }
    }

    public synchronized void refresh() {
        log.info(Messages.get("log.communal.integration.sms.config.sms_config_manager.1"));

        Map<String, String> allConfig = configService.getConfigValues("sms");
        configCache.clear();
        if (allConfig != null) {
            configCache.putAll(allConfig);
        }

        currentProperties = buildProperties();
        currentProviderType = StrUtil.blankToDefault(getCacheValue("providerType", "aliyun"), "aliyun")
                .trim()
                .toLowerCase(Locale.ROOT);

        initialized = true;
        log.info(Messages.get(
                "log.communal.integration.sms.config.sms_config_manager.2",
                currentProviderType,
                currentProperties.getEnabled()));
    }

    public SmsProperties getSmsProperties() {
        init();
        return currentProperties;
    }

    public String getProviderType() {
        init();
        return currentProviderType;
    }

    public boolean isEnabled() {
        init();
        return Boolean.TRUE.equals(currentProperties.getEnabled());
    }

    public String getDefaultTemplateId() {
        init();
        return getCacheValue("defaultTemplateId", "");
    }

    public String getCodeParamName() {
        init();
        return StrUtil.blankToDefault(getCacheValue("codeParamName", "code"), "code")
                .trim();
    }

    public Map<String, String> getCurrentConfig() {
        init();
        Map<String, String> result = new HashMap<>(configCache);
        if (result.containsKey("accessKeySecret")) {
            result.put("accessKeySecret", maskSecret(result.get("accessKeySecret")));
        }
        if (result.containsKey("smsBaoApiKey")) {
            result.put("smsBaoApiKey", maskSecret(result.get("smsBaoApiKey")));
        }
        return result;
    }

    private String maskSecret(String secret) {
        if (StrUtil.isBlank(secret)) {
            return secret;
        }
        if (secret.length() <= 8) {
            return "****";
        }
        return secret.substring(0, 4) + "****" + secret.substring(secret.length() - 4);
    }

    private String getCacheValue(String key, String defaultValue) {
        String value = configCache.get(key);
        return value != null ? value : defaultValue;
    }

    private SmsProperties buildProperties() {
        SmsProperties properties = new SmsProperties();
        properties.setEnabled(Boolean.parseBoolean(getCacheValue("enabled", "false")));
        properties.setEndpoint(getCacheValue("endpoint", ""));
        properties.setAccessKeyId(getCacheValue("accessKeyId", ""));
        properties.setAccessKeySecret(getCacheValue("accessKeySecret", ""));
        properties.setSignName(getCacheValue("signName", ""));
        properties.setSdkAppId(getCacheValue("sdkAppId", ""));
        properties.setSmsBaoUsername(getCacheValue("smsBaoUsername", ""));
        properties.setSmsBaoApiKey(getCacheValue("smsBaoApiKey", ""));
        properties.setSmsBaoProductId(getCacheValue("smsBaoProductId", ""));
        properties.setSmsBaoContentTemplate(getCacheValue("smsBaoContentTemplate", "【右手 AI】您的通知内容为{code}"));
        return properties;
    }
}
