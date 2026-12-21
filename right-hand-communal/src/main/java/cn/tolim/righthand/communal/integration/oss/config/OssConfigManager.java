package cn.tolim.righthand.communal.integration.oss.config;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties.UploadTypeLimit;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OssConfigManager {
    public static final String SYNC_CATEGORY = "storage_sync";
    public static final String SYNC_KEY = "fingerprint";
    private final ConfigService configService;

    @Getter
    private final Map<String, String> configCache = new ConcurrentHashMap<>();

    @Getter
    private volatile OssProperties currentProperties;

    private volatile boolean initialized = false;

    public void init() {
        if (!initialized) {
            refresh();
        }
    }

    public synchronized void refresh() {
        log.info(Messages.get("log.communal.integration.oss.config.oss_config_manager.1"));

        Map<String, String> allConfig = configService.getConfigValues("oss");
        configCache.clear();
        if (!CollectionUtil.isEmpty(allConfig)) {
            configCache.putAll(allConfig);
        }

        currentProperties = buildOssProperties();

        initialized = true;
        log.info(Messages.get(
                "log.communal.integration.oss.config.oss_config_manager.2", currentProperties.getEnabled()));
    }

    public synchronized void synchronizeConfig() {
        Map<String, String> stored = configService.getConfigValues("oss");
        if (!hasResourceAddress(stored)) {
            throw new cn.tolim.righthand.support.exception.ServiceException(
                    Messages.get("error.communal.integration.oss.config.oss_config_manager.1"));
        }
        refresh();
        configService.recordStorageSynchronization(fingerprint(configCache));
    }

    public synchronized Map<String, Object> getConfigurationStatus() {
        Map<String, String> stored = configService.getConfigValues("oss");
        boolean configured = hasResourceAddress(stored);
        init();
        String acknowledged = configService.getConfigValue(SYNC_CATEGORY, SYNC_KEY);
        boolean synchronizedConfig = configured
                && StrUtil.isNotBlank(acknowledged)
                && acknowledged.equals(fingerprint(stored))
                && acknowledged.equals(fingerprint(configCache));
        return Map.of(
                "state",
                !configured ? "UNCONFIGURED" : synchronizedConfig ? "READY" : "UNSYNCED",
                "configured",
                configured,
                "synchronized",
                synchronizedConfig);
    }

    private static boolean hasResourceAddress(Map<String, String> values) {
        try {
            String address = values == null ? null : values.get("resourceAccessDomain");
            if (StrUtil.isBlank(address)) return false;
            URI uri = URI.create(address.trim());
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && StrUtil.isNotBlank(uri.getHost())
                    && uri.getUserInfo() == null
                    && (StrUtil.isBlank(uri.getPath()) || "/".equals(uri.getPath()))
                    && uri.getQuery() == null
                    && uri.getFragment() == null
                    && (uri.getPort() == -1 || (uri.getPort() > 0 && uri.getPort() <= 65535));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String fingerprint(Map<String, String> values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            new TreeMap<>(values).forEach((key, value) -> {
                String text = key.length() + ":" + key + ":" + (value == null ? -1 : value.length()) + ":"
                        + (value == null ? "" : value) + ";";
                digest.update(text.getBytes(StandardCharsets.UTF_8));
            });
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    Messages.get("error.communal.integration.oss.config.oss_config_manager.2"), e);
        }
    }

    public OssProperties getOssProperties() {
        init();
        return currentProperties;
    }

    public boolean isEnabled() {
        init();
        return Boolean.parseBoolean(getCacheValue("enabled", "true"));
    }

    public Map<String, String> getCurrentConfig() {
        init();
        Map<String, String> result = new HashMap<>(configCache);
        desensitize(result, "accessKeyId");
        desensitize(result, "accessKeySecret");
        desensitize(result, "cosSecretId");
        desensitize(result, "cosSecretKey");
        desensitize(result, "qiniuAccessKey");
        desensitize(result, "qiniuSecretKey");
        String mode = Objects.isNull(currentProperties) ? "local" : currentProperties.getUploadMode();
        if ("local".equalsIgnoreCase(mode)) {
            result.remove("endpoint");
            result.remove("accessKeyId");
            result.remove("accessKeySecret");
            result.remove("bucketName");
            result.remove("prefix");
            result.remove("cosRegion");
            result.remove("cosSecretId");
            result.remove("cosSecretKey");
            result.remove("cosBucketName");
            result.remove("cosPrefix");
            result.remove("cosCdnDomain");
            result.remove("qiniuAccessKey");
            result.remove("qiniuSecretKey");
            result.remove("qiniuBucketName");
            result.remove("qiniuPrefix");
        } else if ("cos".equalsIgnoreCase(mode)) {
            result.remove("endpoint");
            result.remove("accessKeyId");
            result.remove("accessKeySecret");
            result.remove("bucketName");
            result.remove("prefix");
            result.remove("localDomain");
            result.remove("qiniuAccessKey");
            result.remove("qiniuSecretKey");
            result.remove("qiniuBucketName");
            result.remove("qiniuPrefix");
        } else if ("qiniu".equalsIgnoreCase(mode)) {
            result.remove("endpoint");
            result.remove("accessKeyId");
            result.remove("accessKeySecret");
            result.remove("bucketName");
            result.remove("prefix");
            result.remove("cosRegion");
            result.remove("cosSecretId");
            result.remove("cosSecretKey");
            result.remove("cosBucketName");
            result.remove("cosPrefix");
            result.remove("cosCdnDomain");
            result.remove("localDomain");
        } else {
            result.remove("cosRegion");
            result.remove("cosSecretId");
            result.remove("cosSecretKey");
            result.remove("cosBucketName");
            result.remove("cosPrefix");
            result.remove("cosCdnDomain");
            result.remove("qiniuAccessKey");
            result.remove("qiniuSecretKey");
            result.remove("qiniuBucketName");
            result.remove("qiniuPrefix");
            result.remove("localDomain");
        }
        return result;
    }

    private String getCacheValue(String key, String defaultValue) {
        String value = configCache.get(key);
        return Objects.isNull(value) ? defaultValue : value;
    }

    private boolean getCacheBoolean(String key, boolean defaultValue) {
        String value = configCache.get(key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        return Boolean.parseBoolean(value);
    }

    private long getCacheLong(String key, long defaultValue) {
        String value = configCache.get(key);
        if (StrUtil.isBlank(value)) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            log.warn(
                    Messages.get("log.communal.integration.oss.config.oss_config_manager.3", key, value, defaultValue));
            return defaultValue;
        }
    }

    private OssProperties buildOssProperties() {
        OssProperties properties = new OssProperties();
        properties.setEnabled(getCacheBoolean("enabled", true));
        String mode = StrUtil.trim(getCacheValue("uploadMode", "local"));
        if (StrUtil.isBlank(mode)
                || (!"local".equalsIgnoreCase(mode)
                        && !"oss".equalsIgnoreCase(mode)
                        && !"cos".equalsIgnoreCase(mode)
                        && !"qiniu".equalsIgnoreCase(mode))) {
            mode = "local";
        }
        properties.setUploadMode(mode.toLowerCase());
        properties.setEndpoint(getCacheValue("endpoint", ""));
        properties.setAccessKeyId(getCacheValue("accessKeyId", ""));
        properties.setAccessKeySecret(getCacheValue("accessKeySecret", ""));
        properties.setBucketName(getCacheValue("bucketName", ""));
        properties.setPrefix(getCacheValue("prefix", ""));
        String legacyDomain = getCacheValue("cdnDomain", "");
        String legacyCosDomain = getCacheValue("cosCdnDomain", "");
        String legacyLocalDomain = getCacheValue("localDomain", "");
        String resourceAccessDomain = getCacheValue(
                "resourceAccessDomain",
                StrUtil.isNotBlank(legacyDomain)
                        ? legacyDomain
                        : StrUtil.isNotBlank(legacyCosDomain) ? legacyCosDomain : legacyLocalDomain);
        properties.setResourceAccessDomain(resourceAccessDomain);
        properties.setCdnDomain(resourceAccessDomain);
        long signedHours = getCacheLong("modelSignedUrlExpireHours", 72L);
        properties.setModelSignedUrlExpireHours((int) Math.max(1L, Math.min(168L, signedHours)));
        properties.setCosRegion(getCacheValue("cosRegion", ""));
        properties.setCosSecretId(getCacheValue("cosSecretId", ""));
        properties.setCosSecretKey(getCacheValue("cosSecretKey", ""));
        properties.setCosBucketName(getCacheValue("cosBucketName", ""));
        properties.setCosPrefix(getCacheValue("cosPrefix", ""));
        properties.setCosCdnDomain(getCacheValue("cosCdnDomain", ""));
        properties.setQiniuAccessKey(getCacheValue("qiniuAccessKey", ""));
        properties.setQiniuSecretKey(getCacheValue("qiniuSecretKey", ""));
        properties.setQiniuBucketName(getCacheValue("qiniuBucketName", ""));
        properties.setQiniuPrefix(getCacheValue("qiniuPrefix", ""));
        properties.setLocalDomain(resourceAccessDomain);
        properties.setImageUrlWhitelist(getCacheValue("imageUrlWhitelist", ""));
        properties.setMaxFileSize(getCacheLong("maxFileSize", 5 * 1024 * 1024L));
        properties.setAllowedExtensions(getCacheValue("allowedExtensions", "jpg,jpeg,png,gif,bmp,webp"));
        properties.setMaxBatchCount((int) getCacheLong("maxBatchCount", 3L));
        properties.setUploadTypeLimits(buildUploadTypeLimits());
        return properties;
    }

    private static final String UPLOAD_TYPE_LIMITS_KEY = "uploadTypeLimits";

    private List<UploadTypeLimit> buildUploadTypeLimits() {
        List<UploadTypeLimit> result = new ArrayList<>();
        String json = getCacheValue(UPLOAD_TYPE_LIMITS_KEY, "");
        if (StrUtil.isBlank(json)) {
            return result;
        }
        JSONArray arr;
        try {
            arr = JSON.parseArray(json);
        } catch (Exception e) {
            log.warn(Messages.get("log.communal.integration.oss.config.oss_config_manager.4", e.getMessage()));
            return result;
        }
        if (CollectionUtil.isEmpty(arr)) {
            return result;
        }
        for (int i = 0; i < arr.size(); i++) {
            try {
                JSONObject obj = arr.getJSONObject(i);
                if (Objects.isNull(obj)) {
                    continue;
                }
                String name = StrUtil.trim(obj.getString("name"));
                Double mb = obj.getDouble("maxSizeMb");
                if (StrUtil.isBlank(name) || Objects.isNull(mb) || mb <= 0) {
                    continue;
                }
                Set<String> extSet = parseExtensions(obj.get("extensions"));
                if (extSet.isEmpty()) {
                    continue;
                }
                UploadTypeLimit limit = new UploadTypeLimit();
                limit.setName(name);
                limit.setMaxSizeMb(mb.longValue());
                limit.setMaxBytes((long) (mb * 1024 * 1024));
                limit.setExtensions(extSet);
                result.add(limit);
            } catch (Exception e) {
                log.warn(Messages.get("log.communal.integration.oss.config.oss_config_manager.5", i, e.getMessage()));
            }
        }
        return result;
    }

    private Set<String> parseExtensions(Object raw) {
        Set<String> extSet = new HashSet<>();
        if (Objects.isNull(raw)) {
            return extSet;
        }
        List<String> parts = new ArrayList<>();
        if (raw instanceof Collection<?> coll) {
            for (Object o : coll) {
                if (Objects.nonNull(o)) {
                    parts.add(String.valueOf(o));
                }
            }
        } else {
            for (String s : String.valueOf(raw).split("[,，\\s]+")) {
                parts.add(s);
            }
        }
        for (String p : parts) {
            String e = StrUtil.trim(p);
            if (StrUtil.isNotBlank(e)) {
                extSet.add(StrUtil.removePrefix(e, ".").toLowerCase());
            }
        }
        return extSet;
    }

    private void desensitize(Map<String, String> map, String key) {
        String value = map.get(key);
        if (StrUtil.isNotBlank(value) && value.length() > 8) {
            map.put(key, value.substring(0, 4) + "****" + value.substring(value.length() - 4));
        }
    }
}
