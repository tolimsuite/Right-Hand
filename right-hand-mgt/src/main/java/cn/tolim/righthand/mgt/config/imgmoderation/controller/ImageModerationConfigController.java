package cn.tolim.righthand.mgt.config.imgmoderation.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.moderation.config.ImageModerationConfigManager;
import cn.tolim.righthand.mgt.config.imgmoderation.dto.ImageModerationConfigSaveRequest;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/config/imgmoderation")
@RequiredArgsConstructor
public class ImageModerationConfigController extends BaseController {

    private static final String CATEGORY = "image_moderation";

    private static final String MASK_FLAG = "****";

    private final ImageModerationConfigManager imageModerationConfigManager;

    private final IRightHandConfigService rightHandConfigService;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        Map<String, String> config = imageModerationConfigManager.getCurrentConfig();
        return AjaxResult.success(config);
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "图片审查配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    public AjaxResult saveConfig(@RequestBody ImageModerationConfigSaveRequest request) {
        if (Objects.isNull(request)) {
            return AjaxResult.error(
                    Messages.get("message.mgt.config.imgmoderation.controller.image_moderation_config_controller.1"));
        }
        try {
            saveBoolean("enabled", request.getEnabled());
            saveString("provider", request.getProvider());
            saveString("tencentRegion", request.getTencentRegion());
            saveString("tencentSecretId", request.getTencentSecretId());
            saveSecret("tencentSecretKey", request.getTencentSecretKey());
            saveBoolean("prioritizeFileUrl", request.getPrioritizeFileUrl());
            saveString("moderationStage", request.getModerationStage());
            saveBoolean("blockOnSuggestionReview", request.getBlockOnSuggestionReview());
            saveBoolean("failOpenOnError", request.getFailOpenOnError());
            saveBoolean("logPassed", request.getLogPassed());
            saveInteger("logRetentionDays", request.getLogRetentionDays());
            return AjaxResult.success(
                    Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.mgt.config.imgmoderation.controller.image_moderation_config_controller.1",
                            e.getMessage()),
                    e);
            return AjaxResult.error(
                    Messages.get("message.mgt.config.imgmoderation.controller.image_moderation_config_controller.2"));
        }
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

    private void saveSecret(String configName, String value) {
        if (StrUtil.isBlank(value) || value.contains(MASK_FLAG)) {
            return;
        }
        rightHandConfigService.upsertConfigValue(CATEGORY, configName, value.trim());
    }
}
