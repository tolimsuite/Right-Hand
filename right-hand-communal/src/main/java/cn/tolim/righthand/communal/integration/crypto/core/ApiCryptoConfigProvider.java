package cn.tolim.righthand.communal.integration.crypto.core;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.crypto.config.ApiCryptoConfig;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ApiCryptoConfigProvider {

    private static final Logger log = LoggerFactory.getLogger(ApiCryptoConfigProvider.class);

    public static final String CATEGORY = "api_crypto";

    public static final String KEY_ENABLED = "enabled";
    public static final String KEY_GZIP_ENABLED = "gzip_enabled";
    public static final String KEY_GZIP_THRESHOLD = "gzip_threshold";
    public static final String KEY_MAX_PLAIN_SIZE = "max_plain_size";
    public static final String KEY_TIMESTAMP_WINDOW = "timestamp_window_ms";
    public static final String KEY_PUBLIC_KEY = "public_key";
    public static final String KEY_PRIVATE_KEY = "private_key";

    private static final long CACHE_TTL_MS = 30_000L;

    private final ConfigService configService;

    private final AtomicReference<ApiCryptoConfig> cache = new AtomicReference<>();

    private volatile long lastLoadMs = 0L;

    public ApiCryptoConfigProvider(ConfigService configService) {
        this.configService = configService;
    }

    public ApiCryptoConfig getConfig() {
        long now = System.currentTimeMillis();
        ApiCryptoConfig cached = cache.get();
        if (cached != null && (now - lastLoadMs) < CACHE_TTL_MS) {
            return cached;
        }
        try {
            ApiCryptoConfig fresh = loadFromDb();
            cache.set(fresh);
            lastLoadMs = now;
            return fresh;
        } catch (Exception e) {
            log.error(Messages.get("log.communal.integration.crypto.core.api_crypto_config_provider.1", CATEGORY), e);
            if (cached != null) {
                return cached;
            }
            ApiCryptoConfig fallback = new ApiCryptoConfig();
            fallback.setEnabled(false);
            return fallback;
        }
    }

    public void refresh() {
        lastLoadMs = 0L;
        cache.set(null);
    }

    private ApiCryptoConfig loadFromDb() {
        ApiCryptoConfig cfg = new ApiCryptoConfig();
        Map<String, String> map;
        try {
            map = configService.getConfigValues(CATEGORY);
        } catch (Exception e) {
            log.warn(Messages.get("log.communal.integration.crypto.core.api_crypto_config_provider.2", CATEGORY));
            cfg.setEnabled(false);
            return cfg;
        }
        cfg.setEnabled(parseBool(map.get(KEY_ENABLED), false));
        cfg.setGzipEnabled(parseBool(map.get(KEY_GZIP_ENABLED), true));
        cfg.setGzipThreshold(parseInt(map.get(KEY_GZIP_THRESHOLD), 1024));
        cfg.setMaxPlainSize(parseLong(map.get(KEY_MAX_PLAIN_SIZE), 20L * 1024 * 1024));
        cfg.setTimestampWindowMs(parseLong(map.get(KEY_TIMESTAMP_WINDOW), 5L * 60 * 1000));
        cfg.setPublicKey(StrUtil.trimToNull(map.get(KEY_PUBLIC_KEY)));
        cfg.setPrivateKey(StrUtil.trimToNull(map.get(KEY_PRIVATE_KEY)));
        return cfg;
    }

    private boolean parseBool(String v, boolean def) {
        if (StrUtil.isBlank(v)) {
            return def;
        }
        return "true".equalsIgnoreCase(v.trim()) || "1".equals(v.trim());
    }

    private int parseInt(String v, int def) {
        if (StrUtil.isBlank(v)) {
            return def;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            log.warn(Messages.get("log.communal.integration.crypto.core.api_crypto_config_provider.3", v, def));
            return def;
        }
    }

    private long parseLong(String v, long def) {
        if (StrUtil.isBlank(v)) {
            return def;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            log.warn(Messages.get("log.communal.integration.crypto.core.api_crypto_config_provider.3", v, def));
            return def;
        }
    }
}
