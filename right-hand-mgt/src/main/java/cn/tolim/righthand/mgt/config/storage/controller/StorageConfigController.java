package cn.tolim.righthand.mgt.config.storage.controller;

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
@RequestMapping("/right-hand-config/storage")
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
            return AjaxResult.error("参数不能为空");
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
            return AjaxResult.success("保存成功，请点击同步配置使配置生效");
        } catch (IllegalArgumentException e) {
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error(e.getMessage());
        } catch (Exception e) {
            log.error("保存文件存储配置失败", e);
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error("保存失败");
        }
    }

    private void validate(StorageConfigSaveRequest request) {
        String mode =
                StrUtil.blankToDefault(request.getUploadMode(), "local").trim().toLowerCase();
        if (!MODES.contains(mode)) {
            log.error("不支持的文件存储方式, mode={}", mode);
            throw new IllegalArgumentException("方式错误");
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
            log.error("模型临时链接有效期非法, hours={}", hours);
            throw new IllegalArgumentException("有效期错误");
        }
        if ("oss".equals(mode)) {
            require(request.getEndpoint(), "OSS地址");
            request.setEndpoint(normalizeOssEndpoint(request.getEndpoint()));
            require(request.getBucketName(), "OSS桶");
            requireSecret(request.getAccessKeyId(), "accessKeyId");
            requireSecret(request.getAccessKeySecret(), "accessKeySecret");
        } else if ("cos".equals(mode)) {
            require(request.getCosRegion(), "COS地域");
            String cosRegion = request.getCosRegion().trim().toLowerCase();
            if (!cosRegion.matches("[a-z0-9-]{3,64}")) {
                log.error("COS地域格式非法, region={}", request.getCosRegion());
                throw new IllegalArgumentException("地域格式错误");
            }
            request.setCosRegion(cosRegion);
            require(request.getCosBucketName(), "COS桶");
            requireSecret(request.getCosSecretId(), "cosSecretId");
            requireSecret(request.getCosSecretKey(), "cosSecretKey");
        } else if ("qiniu".equals(mode)) {
            require(request.getQiniuBucketName(), "七牛空间");
            requireSecret(request.getQiniuAccessKey(), "qiniuAccessKey");
            requireSecret(request.getQiniuSecretKey(), "qiniuSecretKey");
        }
        if (storageOwnershipChanged(request, mode) && hasActiveComposeTask()) {
            log.error("存在未完成合成任务时禁止切换存储归属, targetMode={}", mode);
            throw new IllegalArgumentException("有合成任务处理中");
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
                log.error(
                        "文件存储与腾讯MPS配置不匹配, storageMode={}, cosRegion={}, mpsRegion={}",
                        storageMode,
                        request.getCosRegion(),
                        mediaRegion);
                throw new IllegalArgumentException("处理方式不匹配");
            }
        } else if ("aliyun-ims".equals(processMode)) {
            String ossRegion = parseOssRegion(request.getEndpoint());
            String imsRegion = media.get("aliyunRegion");
            if (!"oss".equals(storageMode) || !StrUtil.equalsIgnoreCase(ossRegion, imsRegion)) {
                log.error(
                        "文件存储与阿里IMS配置不匹配, storageMode={}, ossRegion={}, imsRegion={}",
                        storageMode,
                        ossRegion,
                        imsRegion);
                throw new IllegalArgumentException("处理方式不匹配");
            }
        }
    }

    private String normalizeDomain(String domain) {
        if (StrUtil.isBlank(domain)) {
            throw new IllegalArgumentException("请手动填写文件存储的资源访问地址，再保存并同步配置");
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
                throw new IllegalArgumentException("地址错误");
            }
            String value = domain.trim();
            return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
        } catch (Exception e) {
            log.warn("资源访问地址格式非法");
            throw new IllegalArgumentException("资源访问地址格式错误，请填写协议、域名及实际端口，不要填写路径或查询参数");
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
                throw new IllegalArgumentException("地址错误");
            }
            return host.toLowerCase();
        } catch (Exception e) {
            log.error("OSS Endpoint格式非法, endpoint={}", endpoint);
            throw new IllegalArgumentException("地址错误");
        }
    }

    private void require(String value, String label) {
        if (StrUtil.isBlank(value)) {
            log.error("文件存储必填项为空, label={}", label);
            throw new IllegalArgumentException("配置未填写");
        }
    }

    private void requireSecret(String submitted, String key) {
        if ((StrUtil.isBlank(submitted) || ConfigSecretMask.isPlaceholder(submitted.trim()))
                && StrUtil.isBlank(configService.getConfigValue(CATEGORY, key))) {
            log.error("文件存储密钥未配置, key={}", key);
            throw new IllegalArgumentException("密钥未配置");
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
