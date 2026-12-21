package cn.tolim.righthand.communal.integration.rocketmq.config;

import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.rocketmq.config.properties.RocketMqProperties;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(RocketMqProperties.class)
public class RocketMqConfigManager {

    private final ConfigService configService;

    private static final String CATEGORY = "mq";

    @Getter
    private final Map<String, String> configCache = new HashMap<>();

    @Getter
    private String currentMqType;

    private Boolean enabled;

    private volatile boolean initialized = false;

    public void init() {
        if (!initialized) {
            refresh();
        }
    }

    public void refresh() {
        log.info(Messages.get("log.communal.integration.rocketmq.config.rocket_mq_config_manager.1"));

        Map<String, String> allConfig = new HashMap<>();
        for (String key : new String[] {"mqType", "enabled"}) {
            String value = configService.getConfigValue(CATEGORY, key);
            if (value != null) {
                allConfig.put(key, value);
            }
        }
        configCache.clear();
        if (allConfig != null) {
            configCache.putAll(allConfig);
        }

        currentMqType = getCacheValue("mqType", "rocketmq");
        enabled = Boolean.parseBoolean(getCacheValue("enabled", "false"));

        initialized = true;
        log.info(Messages.get(
                "log.communal.integration.rocketmq.config.rocket_mq_config_manager.2", currentMqType, enabled));
    }

    public boolean isEnabled() {
        init();
        return Boolean.TRUE.equals(enabled);
    }

    public String getMqType() {
        init();
        return currentMqType;
    }

    public boolean isRocketMq() {
        init();
        return "rocketmq".equalsIgnoreCase(currentMqType);
    }

    public boolean isRedis() {
        init();
        return "redis".equalsIgnoreCase(currentMqType);
    }

    public Map<String, String> getCurrentConfig() {
        init();
        return new HashMap<>(configCache);
    }

    private String getCacheValue(String key, String defaultValue) {
        String value = configCache.get(key);
        return value != null ? value.trim() : defaultValue;
    }
}
