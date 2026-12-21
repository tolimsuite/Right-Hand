package cn.tolim.righthand.mgt.config.imagedetection.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.image.DetectImageObjectsInput;
import cn.tolim.righthand.communal.image.DetectImageObjectsResult;
import cn.tolim.righthand.communal.image.ImageDetectionConfig;
import cn.tolim.righthand.communal.image.ImageDetectionConfigManager;
import cn.tolim.righthand.communal.image.ImageDetectionException;
import cn.tolim.righthand.communal.image.ImageDetectionSourceProbe;
import cn.tolim.righthand.communal.image.ImageObjectDetectionService;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.mgt.config.imagedetection.dto.ImageDetectionConfigSaveRequest;
import cn.tolim.righthand.mgt.config.imagedetection.dto.ImageDetectionTestRequest;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/config/image-detection")
@RequiredArgsConstructor
public class ImageDetectionConfigController extends BaseController {
    private static final String CATEGORY = ImageDetectionConfigManager.CATEGORY;
    private final ImageDetectionConfigManager configManager;
    private final cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager mediaCosConfigManager;
    private final ConfigService configService;
    private final IRightHandConfigService rightHandConfigService;
    private final ImageObjectDetectionService detectionService;
    private final ImageDetectionSourceProbe sourceProbe;
    private final RegisteredDetectionImage registeredImage;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        Map<String, String> result = configManager.publicConfig();
        try {
            Map<String, String> oss = configService.getConfigValues("oss");
            result.put("uploadMode", oss.getOrDefault("uploadMode", "local"));
            if ("MEDIA_COS".equals(result.get("credentialSource"))) {
                var cos = mediaCosConfigManager.current();
                result.put("region", StrUtil.nullToEmpty(cos.region()));
                result.put("bucketName", StrUtil.nullToEmpty(cos.bucketName()));
            } else if ("COS_STORAGE".equals(result.get("credentialSource"))) {
                result.put("region", oss.getOrDefault("cosRegion", ""));
                result.put("bucketName", oss.getOrDefault("cosBucketName", ""));
            }
        } catch (RuntimeException e) {
            result.put("uploadMode", "local");
        }
        return AjaxResult.success(result);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "图像主体检测配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult saveConfig(@RequestBody ImageDetectionConfigSaveRequest request) {
        try {
            validate(request);
            save("enabled", request.getEnabled());
            save("provider", "tencent_ci");
            save("credentialSource", request.getCredentialSource());
            if ("DEDICATED".equals(request.getCredentialSource())) {
                save("region", request.getRegion());
                save("bucketName", request.getBucketName());
                saveSecret("secretId", request.getSecretId());
                saveSecret("secretKey", request.getSecretKey());
            }
            Map<String, String> oss = configService.getConfigValues("oss");
            save("cosImageAccessMode", request.getCosImageAccessMode());
            save("connectTimeoutMs", request.getConnectTimeoutMs());
            save("readTimeoutMs", request.getReadTimeoutMs());
            save("maxCallsPerUserMinute", request.getMaxCallsPerUserMinute());
            configManager.current();
            return AjaxResult.success(
                    Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.imagedetection.controller.image_detection_config_controller.1",
                    e.getClass().getSimpleName()));
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return AjaxResult.error(
                    e instanceof ImageDetectionException
                            ? e.getMessage()
                            : Messages.get(
                                    "error.mgt.config.imagedetection.controller.image_detection_config_controller.6"));
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @PostMapping("/test")
    public AjaxResult test(@RequestBody ImageDetectionTestRequest request) {
        long started = System.nanoTime();
        int calls = 0;
        try {
            if (request == null || !Set.of("COS_OBJECT", "VERIFIED_URL").contains(request.getSourceType())) {
                throw new ImageDetectionException(
                        ImageDetectionException.Code.INVALID_IMAGE,
                        Messages.get("error.mgt.config.imagedetection.controller.image_detection_config_controller.1"),
                        0);
            }
            ImageDetectionConfig config = configManager.current();
            if (!config.enabled())
                throw new ImageDetectionException(
                        ImageDetectionException.Code.DISABLED,
                        Messages.get(
                                "error.application_core.canvas.service.impl.canvas_video_subject_detection_service_impl.2"),
                        0);
            DetectImageObjectsInput input;
            String traceId = UUID.randomUUID().toString();
            if ("COS_OBJECT".equals(request.getSourceType())) {
                if (!"COS_OBJECT".equals(config.cosImageAccessMode()) || StrUtil.isNotBlank(request.getImageUrl())) {
                    throw new ImageDetectionException(
                            ImageDetectionException.Code.INVALID_IMAGE,
                            Messages.get("error.communal.image.image_source.1"),
                            0);
                }
                if (!registeredImage.hasCosKey(request.getObjectKey())) {
                    throw new ImageDetectionException(
                            ImageDetectionException.Code.INVALID_IMAGE,
                            Messages.get(
                                    "error.mgt.config.imagedetection.controller.image_detection_config_controller.2"),
                            0);
                }
                input = sourceProbe.cosObject(request.getObjectKey(), config, traceId);
            } else {
                if (StrUtil.isBlank(request.getImageUrl()) || StrUtil.isNotBlank(request.getObjectKey())) {
                    throw new ImageDetectionException(
                            ImageDetectionException.Code.INVALID_IMAGE,
                            Messages.get(
                                    "error.application_core.rps.service.impl.rps_form_image_business_service_impl.4"),
                            0);
                }
                if (!registeredImage.hasUrl(request.getImageUrl())) {
                    throw new ImageDetectionException(
                            ImageDetectionException.Code.INVALID_IMAGE,
                            Messages.get(
                                    "error.mgt.config.imagedetection.controller.image_detection_config_controller.2"),
                            0);
                }
                input = sourceProbe.verifiedUrl(request.getImageUrl(), traceId);
            }
            DetectImageObjectsResult result = detectionService.detect(input, "admin:" + SecurityUtils.getUserId());
            calls = 1;
            return AjaxResult.success(testData(
                    "SUCCESS",
                    calls,
                    result.objects().size(),
                    elapsed(started),
                    null,
                    result.providerRequestId(),
                    result));
        } catch (ImageDetectionException e) {
            calls = e.getProviderCalls();
            return AjaxResult.success(testData(
                    e.getCode().name(), calls, 0, elapsed(started), e.getMessage(), e.getProviderRequestId(), null));
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.config.imagedetection.controller.image_detection_config_controller.2",
                    e.getClass().getSimpleName()));
            return AjaxResult.success(testData(
                    "ERROR",
                    calls,
                    0,
                    elapsed(started),
                    Messages.get("message.mgt.config.imagedetection.controller.image_detection_config_controller.1"),
                    null,
                    null));
        }
    }

    private Map<String, Object> testData(
            String status,
            int calls,
            int count,
            long elapsedMs,
            String error,
            String requestId,
            DetectImageObjectsResult result) {
        Map<String, Object> data = new HashMap<>();
        data.put("status", status);
        data.put("providerCalls", calls);
        data.put("objectCount", count);
        data.put("elapsedMs", elapsedMs);
        data.put("error", error);
        data.put("providerRequestId", requestId);
        data.put("result", result);
        return data;
    }

    private long elapsed(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }

    private void validate(ImageDetectionConfigSaveRequest request) {
        if (request == null
                || !Set.of("COS_STORAGE", "DEDICATED", "MEDIA_COS").contains(request.getCredentialSource())
                || request.getEnabled() == null
                || request.getConnectTimeoutMs() == null
                || request.getReadTimeoutMs() == null
                || request.getMaxCallsPerUserMinute() == null
                || request.getConnectTimeoutMs() < 500
                || request.getConnectTimeoutMs() > 30000
                || request.getReadTimeoutMs() < 1000
                || request.getReadTimeoutMs() > 120000
                || request.getMaxCallsPerUserMinute() < 1
                || request.getMaxCallsPerUserMinute() > 120) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.imagedetection.controller.image_detection_config_controller.3"));
        }
        if ("DEDICATED".equals(request.getCredentialSource())
                && (StrUtil.isBlank(request.getRegion())
                        || !request.getRegion().matches("[a-z0-9-]{3,64}")
                        || StrUtil.isBlank(request.getBucketName())
                        || !request.getBucketName().matches("[a-zA-Z0-9-]+-[0-9]+"))) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.imagedetection.controller.image_detection_config_controller.4"));
        }
        if (request.getCosImageAccessMode() != null
                && !Set.of("COS_OBJECT", "PUBLIC_URL").contains(request.getCosImageAccessMode())) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.imagedetection.controller.image_detection_config_controller.5"));
        }
    }

    private void save(String key, Object value) {
        if (Objects.nonNull(value))
            rightHandConfigService.upsertConfigValue(
                    CATEGORY, key, String.valueOf(value).trim());
    }

    private void saveSecret(String key, String value) {
        if (StrUtil.isNotBlank(value) && !value.contains("****")) save(key, value);
    }
}
