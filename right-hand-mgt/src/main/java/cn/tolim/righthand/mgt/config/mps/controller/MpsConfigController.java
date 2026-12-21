package cn.tolim.righthand.mgt.config.mps.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.config.FfmpegRuntimeValidator;
import cn.tolim.righthand.application.core.compose.config.FfmpegRuntimeValidator.FontValidationException;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.compose.config.MpsProperties;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.tencent.TencentMediaCosConfigManager;
import cn.tolim.righthand.mgt.config.mps.dto.MpsConfigSaveRequest;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/config/mps")
@RequiredArgsConstructor
public class MpsConfigController extends BaseController {

    private static final String CATEGORY = "mps";

    private static final String MASK_FLAG = "****";
    private static final Set<String> PROCESS_MODES = Set.of("tencent-mps", "aliyun-ims", "local-ffmpeg");
    private static final Set<String> ALIYUN_IMS_REGIONS =
            Set.of("cn-shanghai", "cn-beijing", "cn-shenzhen", "cn-hangzhou", "ap-southeast-1", "us-west-1");

    private final ConfigService configService;

    private final IRightHandConfigService rightHandConfigService;

    private final MpsConfigManager mpsConfigManager;
    private final TencentMediaCosConfigManager mediaCosConfigManager;

    private final FfmpegRuntimeValidator ffmpegRuntimeValidator;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        Map<String, String> config = configService.getConfigValues(CATEGORY);
        Map<String, String> result = CollectionUtil.isEmpty(config) ? new HashMap<>() : new HashMap<>(config);
        maskInPlace(result, "secretId");
        maskInPlace(result, "secretKey");
        maskInPlace(result, "tencentSecretId");
        maskInPlace(result, "tencentSecretKey");
        maskInPlace(result, "aliyunAccessKeyId");
        maskInPlace(result, "aliyunAccessKeySecret");
        result.putIfAbsent("processMode", "tencent-mps");
        if (StrUtil.isBlank(result.get("ffmpegFontFile"))) {
            result.put("ffmpegFontFile", MpsProperties.DEFAULT_CJK_FONT_PATH);
        }
        return AjaxResult.success(result);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "视频合成配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    @Transactional(rollbackFor = Exception.class)
    public AjaxResult saveConfig(@RequestBody MpsConfigSaveRequest request) {
        if (Objects.isNull(request)) {
            return AjaxResult.error(
                    Messages.get("message.mgt.config.imgmoderation.controller.image_moderation_config_controller.1"));
        }
        try {
            validateRequest(request);
            saveBoolean("enabled", request.getEnabled());
            saveString("processMode", request.getProcessMode());
            saveSecret("tencentSecretId", firstNonNull(request.getTencentSecretId(), request.getSecretId()));
            saveSecret("tencentSecretKey", firstNonNull(request.getTencentSecretKey(), request.getSecretKey()));
            saveString("tencentRegion", firstNonNull(request.getTencentRegion(), request.getRegion()));
            saveString("tencentCallbackUrl", request.getTencentCallbackUrl());
            saveInteger("tencentMaxConcurrency", request.getTencentMaxConcurrency());
            saveSecret("aliyunAccessKeyId", request.getAliyunAccessKeyId());
            saveSecret("aliyunAccessKeySecret", request.getAliyunAccessKeySecret());
            saveString("aliyunRegion", request.getAliyunRegion());
            saveString("aliyunCallbackUrl", request.getAliyunCallbackUrl());
            saveInteger("aliyunMaxConcurrency", request.getAliyunMaxConcurrency());
            saveString("ffmpegPath", request.getFfmpegPath());
            saveString("ffprobePath", request.getFfprobePath());
            saveString("ffmpegTempDir", request.getFfmpegTempDir());
            saveInteger("ffmpegTimeoutSeconds", request.getFfmpegTimeoutSeconds());
            saveInteger("ffmpegMaxConcurrency", request.getFfmpegMaxConcurrency());
            saveInteger("ffmpegThreads", request.getFfmpegThreads());
            saveString("ffmpegFontFile", request.getFfmpegFontFile());
            saveString("outputDir", request.getOutputDir());
            saveString("outputResolution", request.getOutputResolution());
            saveString("codec", request.getCodec());
            saveDecimal("tencentPriceSd", request.getTencentPriceSd());
            saveDecimal("tencentPriceHd", request.getTencentPriceHd());
            saveDecimal("tencentPriceFhd", request.getTencentPriceFhd());
            saveDecimal("tencentPrice2k", request.getTencentPrice2k());
            saveDecimal("tencentPrice4k", request.getTencentPrice4k());
            saveDecimal("aliyunPriceSd", request.getAliyunPriceSd());
            saveDecimal("aliyunPriceHd", request.getAliyunPriceHd());
            saveDecimal("aliyunPriceFhd", request.getAliyunPriceFhd());
            saveDecimal("aliyunPrice2k", request.getAliyunPrice2k());
            saveDecimal("aliyunPrice4k", request.getAliyunPrice4k());
            saveDecimal("localUnitPrice", request.getLocalUnitPrice());
            saveInteger("creditRate", request.getCreditRate());
            saveDecimal("profitMultiplier", request.getProfitMultiplier());
            refreshAfterCommit();
            return AjaxResult.success(
                    Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
        } catch (IllegalArgumentException e) {
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error(e.getMessage());
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.1", e.getMessage()), e);
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus()
                    .setRollbackOnly();
            return AjaxResult.error(Messages.get("message.mgt.config.mps.controller.mps_config_controller.1"));
        }
    }

    private void validateRequest(MpsConfigSaveRequest request) {
        String mode = StrUtil.blankToDefault(request.getProcessMode(), "tencent-mps")
                .trim()
                .toLowerCase();
        if (!PROCESS_MODES.contains(mode)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.2", mode));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.8"));
        }
        request.setProcessMode(mode);
        validateCommonFields(request, mode);
        Map<String, String> storage = configService.getConfigValues("oss");
        if (storage == null) {
            storage = Map.of();
        }
        String storageMode = StrUtil.blankToDefault(storage.get("uploadMode"), "local")
                .trim()
                .toLowerCase();
        if ("tencent-mps".equals(mode)) {
            validatePositive(request.getTencentMaxConcurrency(), "腾讯并发");
            var processingCos = mediaCosConfigManager.forMps();
            if (!processingCos.configured())
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.1"));
            String region = StrUtil.blankToDefault(firstNonNull(request.getTencentRegion(), request.getRegion()), "");
            region = region.trim().toLowerCase();
            if (!region.matches("[a-z0-9-]{3,64}")) {
                log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.3", region));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.2"));
            }
            request.setTencentRegion(region);
            if (!region.equalsIgnoreCase(processingCos.region())) {
                log.error(Messages.get(
                        "log.mgt.config.mps.controller.mps_config_controller.4", region, processingCos.region()));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.3"));
            }
            validateEnabledSecrets(
                    request.getEnabled(),
                    firstNonNull(request.getTencentSecretId(), request.getSecretId()),
                    firstNonNull(request.getTencentSecretKey(), request.getSecretKey()),
                    firstNotBlank(
                            configService.getConfigValue(CATEGORY, "tencentSecretId"),
                            configService.getConfigValue(CATEGORY, "secretId")),
                    firstNotBlank(
                            configService.getConfigValue(CATEGORY, "tencentSecretKey"),
                            configService.getConfigValue(CATEGORY, "secretKey")),
                    "腾讯密钥");
            validateCallback(request.getTencentCallbackUrl());
        } else if ("aliyun-ims".equals(mode)) {
            validatePositive(request.getAliyunMaxConcurrency(), "阿里并发");
            if (!"oss".equals(storageMode)) {
                log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.5", storageMode));
                throw new IllegalArgumentException(
                        Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.7"));
            }
            String imsRegion =
                    StrUtil.blankToDefault(request.getAliyunRegion(), "").trim().toLowerCase();
            if (!ALIYUN_IMS_REGIONS.contains(imsRegion)) {
                log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.6", imsRegion));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.4"));
            }
            request.setAliyunRegion(imsRegion);
            String ossRegion = parseOssRegion(storage.get("endpoint"));
            if (StrUtil.isBlank(ossRegion) || !imsRegion.equalsIgnoreCase(ossRegion)) {
                log.error(Messages.get(
                        "log.mgt.config.mps.controller.mps_config_controller.7",
                        imsRegion,
                        ossRegion,
                        storage.get("endpoint")));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.3"));
            }
            validateEnabledSecrets(
                    request.getEnabled(),
                    request.getAliyunAccessKeyId(),
                    request.getAliyunAccessKeySecret(),
                    configService.getConfigValue(CATEGORY, "aliyunAccessKeyId"),
                    configService.getConfigValue(CATEGORY, "aliyunAccessKeySecret"),
                    "阿里密钥");
            validateCallback(request.getAliyunCallbackUrl());
        } else {
            validatePositive(request.getFfmpegMaxConcurrency(), "本地并发");
            validateFfmpegRuntime(request);
            if (request.getFfmpegTimeoutSeconds() == null
                    || request.getFfmpegTimeoutSeconds() < 60
                    || request.getFfmpegTimeoutSeconds() > 21600
                    || request.getFfmpegThreads() == null
                    || request.getFfmpegThreads() < 0
                    || request.getFfmpegThreads() > 256) {
                log.error(Messages.get(
                        "log.mgt.config.mps.controller.mps_config_controller.8",
                        request.getFfmpegTimeoutSeconds(),
                        request.getFfmpegThreads()));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.5"));
            }
        }
        validateNonNegative(
                request.getTencentPriceSd(),
                request.getTencentPriceHd(),
                request.getTencentPriceFhd(),
                request.getTencentPrice2k(),
                request.getTencentPrice4k(),
                request.getAliyunPriceSd(),
                request.getAliyunPriceHd(),
                request.getAliyunPriceFhd(),
                request.getAliyunPrice2k(),
                request.getAliyunPrice4k(),
                request.getLocalUnitPrice());
    }

    private void validateFfmpegRuntime(MpsConfigSaveRequest request) {
        String ffmpegPath = StrUtil.blankToDefault(request.getFfmpegPath(), "").trim();
        String ffprobePath =
                StrUtil.blankToDefault(request.getFfprobePath(), "").trim();
        boolean defaultRuntime = (StrUtil.isBlank(ffmpegPath) && StrUtil.isBlank(ffprobePath))
                || ("ffmpeg".equals(ffmpegPath) && "ffprobe".equals(ffprobePath))
                || (MpsProperties.DEFAULT_FFMPEG_PATH.equals(ffmpegPath)
                        && MpsProperties.DEFAULT_FFPROBE_PATH.equals(ffprobePath));
        if (defaultRuntime) {
            request.setFfmpegPath(MpsProperties.DEFAULT_FFMPEG_PATH);
            request.setFfprobePath(MpsProperties.DEFAULT_FFPROBE_PATH);
            ffmpegPath = MpsProperties.DEFAULT_FFMPEG_PATH;
            ffprobePath = MpsProperties.DEFAULT_FFPROBE_PATH;
        } else if (StrUtil.hasBlank(ffmpegPath, ffprobePath)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.9"));
            throw new IllegalArgumentException(Messages.get("error.mgt.config.mps.controller.mps_config_controller.6"));
        } else {
            try {
                ffmpegRuntimeValidator.validate(ffmpegPath, ffprobePath);
                request.setFfmpegPath(ffmpegPath);
                request.setFfprobePath(ffprobePath);
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.mgt.config.mps.controller.mps_config_controller.10",
                                ffmpegPath,
                                ffprobePath,
                                e.getMessage()),
                        e);
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.7"));
            }
        }

        String fontPath =
                StrUtil.blankToDefault(request.getFfmpegFontFile(), "").trim();
        if (StrUtil.isBlank(fontPath)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.11"));
            throw new IllegalArgumentException(Messages.get("error.mgt.config.mps.controller.mps_config_controller.8"));
        }
        try {
            ffmpegRuntimeValidator.validateFont(ffmpegPath, ffprobePath, fontPath);
            request.setFfmpegFontFile(fontPath);
        } catch (FontValidationException e) {
            log.error(
                    Messages.get("log.mgt.config.mps.controller.mps_config_controller.12", fontPath, e.getMessage()),
                    e);
            throw new IllegalArgumentException(e.getUserMessage());
        }
    }

    private void validateCommonFields(MpsConfigSaveRequest request, String mode) {
        String resolution =
                StrUtil.blankToDefault(request.getOutputResolution(), "").trim().toUpperCase();
        if (!Set.of("SD", "HD", "FHD", "2K", "4K").contains(resolution)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.13", resolution));
            throw new IllegalArgumentException(Messages.get("error.mgt.config.mps.controller.mps_config_controller.9"));
        }
        request.setOutputResolution(resolution);
        String codec = StrUtil.blankToDefault(request.getCodec(), "").trim().toUpperCase();
        Set<String> codecs = "tencent-mps".equals(mode)
                ? Set.of("H.264")
                : "aliyun-ims".equals(mode) ? Set.of("H.264", "H.265") : Set.of("H.264", "H.265", "AV1");
        if (!codecs.contains(codec)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.14", mode, codec));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.mps.controller.mps_config_controller.10"));
        }
        request.setCodec(codec);
        String outputDir =
                StrUtil.blankToDefault(request.getOutputDir(), "").trim().replace('\\', '/');
        if (StrUtil.isBlank(outputDir)
                || outputDir.contains("..")
                || outputDir.contains("?")
                || outputDir.contains("#")
                || outputDir.contains(":")
                || outputDir.startsWith("//")
                || outputDir.chars().anyMatch(Character::isISOControl)) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.15", outputDir));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.mps.controller.mps_config_controller.11"));
        }
        if (!outputDir.startsWith("/")) {
            outputDir = "/" + outputDir;
        }
        if (!outputDir.endsWith("/")) {
            outputDir = outputDir + "/";
        }
        request.setOutputDir(outputDir);
        if (request.getCreditRate() == null
                || request.getCreditRate() < 1
                || request.getCreditRate() > 100000
                || request.getProfitMultiplier() == null
                || request.getProfitMultiplier().signum() < 0
                || request.getProfitMultiplier().compareTo(new BigDecimal("100")) > 0) {
            log.error(Messages.get(
                    "log.mgt.config.mps.controller.mps_config_controller.16",
                    request.getCreditRate(),
                    request.getProfitMultiplier()));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.mps.controller.mps_config_controller.12"));
        }
    }

    private void validateCallback(String callbackUrl) {
        if (StrUtil.isBlank(callbackUrl)) {
            return;
        }
        try {
            java.net.URI uri = java.net.URI.create(callbackUrl.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || StrUtil.isBlank(uri.getHost())
                    || StrUtil.isNotBlank(uri.getUserInfo())
                    || StrUtil.isNotBlank(uri.getFragment())) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.13"));
            }
        } catch (Exception e) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.17", callbackUrl));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.mps.controller.mps_config_controller.13"));
        }
    }

    private void validatePositive(Integer value, String label) {
        if (value == null || value < 1 || value > 1000) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.18", label, value));
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.config.mps.controller.mps_config_controller.14"));
        }
    }

    private void validateEnabledSecrets(
            Boolean enabled,
            String submittedId,
            String submittedSecret,
            String storedId,
            String storedSecret,
            String label) {
        if (Boolean.TRUE.equals(enabled)
                && (!hasSubmittedOrStoredSecret(submittedId, storedId)
                        || !hasSubmittedOrStoredSecret(submittedSecret, storedSecret))) {
            log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.19", label));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.auth.service.impl.api_crypto_service_impl.1"));
        }
    }

    private boolean hasSubmittedOrStoredSecret(String submitted, String stored) {
        return StrUtil.isNotBlank(submitted) && !submitted.contains(MASK_FLAG) || StrUtil.isNotBlank(stored);
    }

    private void validateNonNegative(BigDecimal... values) {
        for (BigDecimal value : values) {
            if (value != null && value.signum() < 0) {
                log.error(Messages.get("log.mgt.config.mps.controller.mps_config_controller.20", value));
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.config.mps.controller.mps_config_controller.15"));
            }
        }
    }

    private String parseOssRegion(String endpoint) {
        String value = StrUtil.blankToDefault(endpoint, "").trim().toLowerCase();
        value = value.replaceFirst("^https?://", "");
        int slash = value.indexOf('/');
        if (slash >= 0) {
            value = value.substring(0, slash);
        }
        int dot = value.indexOf('.');
        String host = dot >= 0 ? value.substring(0, dot) : value;
        host = host.replace("-internal", "").replace("-intranet", "");
        return host.startsWith("oss-") ? host.substring(4) : "";
    }

    private String firstNonNull(String preferred, String fallback) {
        return preferred != null ? preferred : fallback;
    }

    private String firstNotBlank(String preferred, String fallback) {
        return StrUtil.isNotBlank(preferred) ? preferred : fallback;
    }

    private void refreshAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            mpsConfigManager.refresh();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                mpsConfigManager.refresh();
            }
        });
    }

    private void saveString(String configName, String value) {
        if (Objects.isNull(value)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, value.trim());
    }

    private void saveBoolean(String configName, Boolean value) {
        if (Objects.isNull(value)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, String.valueOf(value));
    }

    private void saveInteger(String configName, Integer value) {
        if (Objects.isNull(value)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, String.valueOf(value));
    }

    private void saveDecimal(String configName, BigDecimal value) {
        if (Objects.isNull(value)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, value.toPlainString());
    }

    private void saveSecret(String configName, String value) {
        if (StrUtil.isBlank(value) || value.contains(MASK_FLAG)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, value.trim());
    }

    private void maskInPlace(Map<String, String> map, String key) {
        String value = map.get(key);
        if (StrUtil.isBlank(value)) {
            return;
        }
        if (value.length() > 8) {
            map.put(key, value.substring(0, 4) + MASK_FLAG + value.substring(value.length() - 4));
        } else {
            map.put(key, MASK_FLAG);
        }
    }
}
