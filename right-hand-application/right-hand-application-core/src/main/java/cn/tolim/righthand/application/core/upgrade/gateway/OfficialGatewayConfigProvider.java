package cn.tolim.righthand.application.core.upgrade.gateway;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OfficialGatewayConfigProvider {

    private static final long CACHE_TTL_MS = 30_000L;

    private final ConfigService configService;

    private final AtomicReference<OfficialGatewayConfig> cache = new AtomicReference<>();

    private volatile long lastLoadMs = 0L;

    public OfficialGatewayConfig getConfig() {
        long now = System.currentTimeMillis();
        OfficialGatewayConfig cached = cache.get();
        if (cached != null && (now - lastLoadMs) < CACHE_TTL_MS) {
            return cached;
        }
        try {
            OfficialGatewayConfig fresh = loadFromDb();
            cache.set(fresh);
            lastLoadMs = now;
            return fresh;
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.upgrade.gateway.official_gateway_config_provider.1",
                            UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY),
                    e);
            if (cached != null) {
                return cached;
            }
            OfficialGatewayConfig fallback = new OfficialGatewayConfig();
            fallback.setEnabled(false);
            return fallback;
        }
    }

    public void refresh() {
        lastLoadMs = 0L;
        cache.set(null);
    }

    private OfficialGatewayConfig loadFromDb() {
        OfficialGatewayConfig config = new OfficialGatewayConfig();
        Map<String, String> map;
        try {
            map = configService.getConfigValues(UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY);
        } catch (Exception e) {
            config.setEnabled(false);
            return config;
        }
        String enabled = map.get(UpgradeConfigKeys.KEY_GATEWAY_ENABLED);
        config.setEnabled(
                StrUtil.isNotBlank(enabled) && ("true".equalsIgnoreCase(enabled.trim()) || "1".equals(enabled.trim())));
        config.setBaseUrl(StrUtil.blankToDefault(
                StrUtil.trimToNull(map.get(UpgradeConfigKeys.KEY_GATEWAY_BASE_URL)),
                UpgradeConfigKeys.DEFAULT_OFFICIAL_API_BASE_URL));
        config.setApiKey(StrUtil.trimToNull(map.get(UpgradeConfigKeys.KEY_GATEWAY_API_KEY)));
        config.setExcludedModelIds(parseIds(map.get(UpgradeConfigKeys.KEY_GATEWAY_EXCLUDED_MODEL_IDS)));
        config.setExcludedProviderIds(parseIds(map.get(UpgradeConfigKeys.KEY_GATEWAY_EXCLUDED_PROVIDER_IDS)));
        return config;
    }

    private Set<Long> parseIds(String raw) {
        if (StrUtil.isBlank(raw)) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(StrUtil::isNotBlank)
                .filter(item -> item.chars().allMatch(Character::isDigit))
                .map(this::parseLongSafely)
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .collect(Collectors.toUnmodifiableSet());
    }

    private Long parseLongSafely(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            log.warn(Messages.get(
                    "log.application_core.upgrade.gateway.official_gateway_config_provider.2", value.length()));
            return null;
        }
    }
}
