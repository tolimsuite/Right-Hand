package cn.tolim.righthand.mgt.config.storage.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.config.test.ConfigTestRequest;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.mgt.config.ConfigSecretMask;
import cn.tolim.righthand.mgt.config.storage.dto.StorageConfigSaveRequest;
import cn.tolim.righthand.mgt.config.test.tester.OssConnectivityTester;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/config/storage")
@RequiredArgsConstructor
public class StorageConfigController extends BaseController {
    private static final String CATEGORY = "oss";
    private static final Set<String> MODES = Set.of("local", "oss", "cos", "qiniu");

    private final ConfigService configService;
    private final IRightHandConfigService rightHandConfigService;
    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final OssConnectivityTester ossConnectivityTester;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        Map<String, String> values = new java.util.HashMap<>();
        Map<String, String> stored = configService.getConfigValues(CATEGORY);
        if (stored != null) {
            values.putAll(stored);
        }
        mask(values, "accessKeyId");
        mask(values, "accessKeySecret");
        mask(values, "cosSecretId");
        mask(values, "cosSecretKey");
        mask(values, "qiniuAccessKey");
        mask(values, "qiniuSecretKey");
        values.putIfAbsent("uploadMode", "local");
        values.putIfAbsent("modelSignedUrlExpireHours", "72");
        return AjaxResult.success(values);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "文件存储配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult saveConfig(@RequestBody StorageConfigSaveRequest request) {
        if (request == null) {
            return AjaxResult.error(
                    Messages.get("message.mgt.config.imgmoderation.controller.image_moderation_config_controller.1"));
        }
        try {
            validate(request);
            saveValue("enabled", request.getEnabled());
            saveValue("uploadMode", request.getUploadMode());
            saveValue("endpoint", request.getEndpoint());
            saveSecret("accessKeyId", request.getAccessKeyId());
            saveSecret("accessKeySecret", request.getAccessKeySecret());
            saveValue("bucketName", request.getBucketName());
            saveValue("prefix", request.getPrefix());
            saveValue("cosRegion", request.getCosRegion());
            saveSecret("cosSecretId", request.getCosSecretId());
            saveSecret("cosSecretKey", request.getCosSecretKey());
            saveValue("cosBucketName", request.getCosBucketName());
            saveValue("cosPrefix", request.getCosPrefix());
            saveValue("cosCdnDomain", request.getCosCdnDomain());
            saveSecret("qiniuAccessKey", request.getQiniuAccessKey());
            saveSecret("qiniuSecretKey", request.getQiniuSecretKey());
            saveValue("qiniuBucketName", request.getQiniuBucketName());
            saveValue("qiniuPrefix", request.getQiniuPrefix());
            saveValue("resourceAccessDomain", normalizeDomain(request.getResourceAccessDomain()));
            saveValue("modelSignedUrlExpireHours", request.getModelSignedUrlExpireHours());
            saveValue("imageUrlWhitelist", request.getImageUrlWhitelist());
            saveValue("maxFileSize", request.getMaxFileSize());
            saveValue("allowedExtensions", request.getAllowedExtensions());
            saveValue("maxBatchCount", request.getMaxBatchCount());
            saveValue("uploadTypeLimits", request.getUploadTypeLimits());
            return AjaxResult.success(
                    Messages.get("message.mgt.config.storage.controller.storage_config_controller.1"));
        } catch (IllegalArgumentException e) {
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error(e.getMessage());
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.1"), e);
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error(Messages.get("message.mgt.config.mps.controller.mps_config_controller.1"));
        }
    }

    private void validate(StorageConfigSaveRequest request) {
        String mode =
                StrUtil.blankToDefault(request.getUploadMode(), "local").trim().toLowerCase();
        if (!MODES.contains(mode)) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.2", mode));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.8"));
        }
        request.setUploadMode(mode);
        normalizeDomain(request.getResourceAccessDomain());
        if ("local".equals(mode)) {
            ConfigTestRequest probe = new ConfigTestRequest();
            probe.setPayload(Map.of(
                    "uploadMode",
                    mode,
                    "resourceAccessDomain",
                    StrUtil.trimToEmpty(request.getResourceAccessDomain())));
            ConfigTestResult result = ossConnectivityTester.test(probe);
            if (!result.isSuccess()) {
                throw new IllegalArgumentException(result.getMessage());
            }
        }
        Integer hours = request.getModelSignedUrlExpireHours();
        if (hours == null || hours < 1 || hours > 168) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.3", hours));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.1"));
        }
        if ("oss".equals(mode)) {
            require(
                    request.getEndpoint(),
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.8"));
            request.setEndpoint(normalizeOssEndpoint(request.getEndpoint()));
            require(
                    request.getBucketName(),
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.9"));
            requireSecret(request.getAccessKeyId(), "accessKeyId");
            requireSecret(request.getAccessKeySecret(), "accessKeySecret");
        } else if ("cos".equals(mode)) {
            require(
                    request.getCosRegion(),
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.10"));
            String cosRegion = request.getCosRegion().trim().toLowerCase();
            if (!cosRegion.matches("[a-z0-9-]{3,64}")) {
                log.error(Messages.get(
                        "log.mgt.config.storage.controller.storage_config_controller.4", request.getCosRegion()));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.2"));
            }
            request.setCosRegion(cosRegion);
            require(
                    request.getCosBucketName(),
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.11"));
            requireSecret(request.getCosSecretId(), "cosSecretId");
            requireSecret(request.getCosSecretKey(), "cosSecretKey");
        } else if ("qiniu".equals(mode)) {
            require(
                    request.getQiniuBucketName(),
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.12"));
            requireSecret(request.getQiniuAccessKey(), "qiniuAccessKey");
            requireSecret(request.getQiniuSecretKey(), "qiniuSecretKey");
        }
        if (storageOwnershipChanged(request, mode) && hasActiveComposeTask()) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.5", mode));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.2"));
        }
        validateMediaProcessOwnership(request, mode);
    }

    private boolean storageOwnershipChanged(StorageConfigSaveRequest request, String mode) {
        Map<String, String> current = configService.getConfigValues(CATEGORY);
        if (current == null) {
            current = Map.of();
        }
        String currentMode =
                StrUtil.blankToDefault(current.get("uploadMode"), "local").toLowerCase();
        if (!mode.equals(currentMode)) {
            return true;
        }
        if ("cos".equals(mode)) {
            return !StrUtil.equals(request.getCosBucketName(), current.get("cosBucketName"))
                    || !StrUtil.equalsIgnoreCase(request.getCosRegion(), current.get("cosRegion"));
        }
        if ("oss".equals(mode)) {
            String currentEndpoint = current.get("endpoint");
            return !StrUtil.equals(request.getBucketName(), current.get("bucketName"))
                    || StrUtil.isBlank(currentEndpoint)
                    || !StrUtil.equalsIgnoreCase(
                            normalizeOssEndpoint(request.getEndpoint()), normalizeOssEndpoint(currentEndpoint));
        }
        if ("qiniu".equals(mode)) {
            return !StrUtil.equals(request.getQiniuBucketName(), current.get("qiniuBucketName"));
        }
        return false;
    }

    private boolean hasActiveComposeTask() {
        Long count = rightHandMediaTaskMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RightHandMediaTask>()
                        .eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE)
                        .in(
                                RightHandMediaTask::getStatus,
                                MediaTaskStatus.QUEUED.name(),
                                MediaTaskStatus.PENDING.name(),
                                MediaTaskStatus.WAIT_CALLBACK.name(),
                                MediaTaskStatus.WAIT_POLL.name(),
                                MediaTaskStatus.PROCESSING.name()));
        return count != null && count > 0;
    }

    private void validateMediaProcessOwnership(StorageConfigSaveRequest request, String storageMode) {
        if (!Boolean.parseBoolean(configService.getConfigValue("mps", "enabled"))) {
            return;
        }
        Map<String, String> media = configService.getConfigValues("mps");
        if (media == null || media.isEmpty()) {
            return;
        }
        if (!Boolean.parseBoolean(media.getOrDefault("enabled", "false"))) {
            return;
        }
        String processMode = media.getOrDefault("processMode", "tencent-mps");
        if ("tencent-mps".equals(processMode)) {
            String mediaRegion = firstNotBlank(media.get("tencentRegion"), media.get("region"));
            if (!"cos".equals(storageMode) || !StrUtil.equalsIgnoreCase(mediaRegion, request.getCosRegion())) {
                log.error(Messages.get(
                        "log.mgt.config.storage.controller.storage_config_controller.6",
                        storageMode,
                        request.getCosRegion(),
                        mediaRegion));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.storage.controller.storage_config_controller.3"));
            }
        } else if ("aliyun-ims".equals(processMode)) {
            String ossRegion = parseOssRegion(request.getEndpoint());
            String imsRegion = media.get("aliyunRegion");
            if (!"oss".equals(storageMode) || !StrUtil.equalsIgnoreCase(ossRegion, imsRegion)) {
                log.error(Messages.get(
                        "log.mgt.config.storage.controller.storage_config_controller.7",
                        storageMode,
                        ossRegion,
                        imsRegion));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.storage.controller.storage_config_controller.3"));
            }
        }
    }

    private String normalizeDomain(String domain) {
        if (StrUtil.isBlank(domain)) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.4"));
        }
        try {
            URI uri = URI.create(domain.trim());
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || StrUtil.isBlank(uri.getHost())
                    || StrUtil.isNotBlank(uri.getUserInfo())
                    || (uri.getPort() != -1 && (uri.getPort() <= 0 || uri.getPort() > 65535))
                    || (StrUtil.isNotBlank(uri.getPath()) && !"/".equals(uri.getPath()))
                    || StrUtil.isNotBlank(uri.getQuery())
                    || StrUtil.isNotBlank(uri.getFragment())) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.storage.controller.storage_config_controller.5"));
            }
            String value = domain.trim();
            return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.config.storage.controller.storage_config_controller.8"));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.6"));
        }
    }

    private String parseOssRegion(String endpoint) {
        String value = StrUtil.blankToDefault(endpoint, "").trim().toLowerCase().replaceFirst("^https?://", "");
        int dot = value.indexOf('.');
        String host = dot >= 0 ? value.substring(0, dot) : value;
        host = host.replace("-internal", "").replace("-intranet", "");
        return host.startsWith("oss-") ? host.substring(4) : "";
    }

    private String normalizeOssEndpoint(String endpoint) {
        String value = StrUtil.blankToDefault(endpoint, "").trim();
        try {
            URI uri = URI.create(value.matches("(?i)^https?://.*") ? value : "https://" + value);
            String host = uri.getHost();
            if (StrUtil.isBlank(host)
                    || !host.toLowerCase().matches("^oss-[a-z0-9-]+(?:-internal|-intranet)?\\.aliyuncs\\.com$")
                    || StrUtil.isNotBlank(uri.getUserInfo())
                    || uri.getPort() != -1
                    || (StrUtil.isNotBlank(uri.getPath()) && !"/".equals(uri.getPath()))
                    || StrUtil.isNotBlank(uri.getQuery())
                    || StrUtil.isNotBlank(uri.getFragment())) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.storage.controller.storage_config_controller.5"));
            }
            return host.toLowerCase();
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.9", endpoint));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.5"));
        }
    }

    private void require(String value, String label) {
        if (StrUtil.isBlank(value)) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.10", label));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.storage.controller.storage_config_controller.7"));
        }
    }

    private void requireSecret(String submitted, String key) {
        if ((StrUtil.isBlank(submitted) || ConfigSecretMask.isPlaceholder(submitted.trim()))
                && StrUtil.isBlank(configService.getConfigValue(CATEGORY, key))) {
            log.error(Messages.get("log.mgt.config.storage.controller.storage_config_controller.11", key));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.auth.service.impl.api_crypto_service_impl.1"));
        }
    }

    private String firstNotBlank(String first, String second) {
        return StrUtil.isNotBlank(first) ? first : second;
    }

    private void saveSecret(String key, String value) {
        if (StrUtil.isBlank(value) || ConfigSecretMask.isPlaceholder(value.trim())) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, key, value.trim());
    }

    private void mask(Map<String, String> values, String key) {
        String value = values.get(key);
        if (StrUtil.isBlank(value)) {
            return;
        }
        values.put(key, ConfigSecretMask.display(value));
    }

    private void saveValue(String key, Object value) {
        if (Objects.nonNull(value)) {
            String text = value instanceof String ? ((String) value).trim() : String.valueOf(value);
            rightHandConfigService.upsertConfigValue(CATEGORY, key, text);
        }
    }
}
