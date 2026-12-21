package cn.tolim.righthand.mgt.config.asr;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.compose.dto.TencentAsrConfigUpdateCommand;
import cn.tolim.righthand.application.core.compose.dto.TencentAsrTestRequest;
import cn.tolim.righthand.application.core.compose.service.TencentAsrAdminConfigService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(API_PATH + "/config/tencent-asr")
@RequiredArgsConstructor
public class TencentAsrConfigController extends BaseController {

    private final TencentAsrAdminConfigService configService;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        return AjaxResult.success(configService.getMaskedConfig());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "腾讯云语音识别配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    public AjaxResult saveConfig(@RequestBody TencentAsrConfigUpdateCommand request) {
        configService.save(request);
        return AjaxResult.success(Messages.get("message.consumer.projectgenconfig.project_gen_config_controller.1"));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "腾讯云语音识别测试", businessType = BusinessType.OTHER, isSaveRequestData = false, isSaveResponseData = false)
    @PostMapping(value = "/test", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AjaxResult test(@Valid @ModelAttribute TencentAsrTestRequest request) {
        return AjaxResult.success(configService.test(request));
    }
}
