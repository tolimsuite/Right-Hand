package cn.tolim.righthand.mgt.config.wxnotify.controller;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.notify.config.WechatNotifyConfig;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyConfigService;
import cn.tolim.righthand.application.core.notify.service.IWechatNotifyService;
import cn.tolim.righthand.communal.annotation.Log;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.communal.integration.wxlogin.core.WxLoginTemplateFactory;
import cn.tolim.righthand.mgt.config.wxnotify.dto.WechatNotifyTestRequest;
import cn.tolim.righthand.support.enums.BusinessType;
import cn.tolim.righthand.support.result.AjaxResult;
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
@RequestMapping("/right-hand-config/wxnotify")
@RequiredArgsConstructor
public class WechatNotifyConfigController extends BaseController {
    private final IWechatNotifyConfigService wechatNotifyConfigService;
    private final IWechatNotifyService wechatNotifyService;
    private final WxLoginTemplateFactory wxLoginTemplateFactory;

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/config")
    public AjaxResult getConfig() {
        return success(wechatNotifyConfigService.getConfig());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "微信公众号推送配置", businessType = BusinessType.UPDATE)
    @PostMapping("/config")
    public AjaxResult saveConfig(@RequestBody WechatNotifyConfig request) {
        if (Objects.isNull(request)) {
            return AjaxResult.error("参数不能为空");
        }
        return success(wechatNotifyConfigService.saveConfig(request));
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/status")
    public AjaxResult status() {
        return success(wechatNotifyConfigService.getStatus());
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @GetMapping("/templates")
    public AjaxResult templates() {
        try {
            Object templates = wxLoginTemplateFactory
                    .getWxMpServiceWithoutCheck()
                    .getTemplateMsgService()
                    .getAllPrivateTemplate();
            return success(templates);
        } catch (Exception e) {
            log.error("获取微信公众号模板列表失败", e);
            return AjaxResult.error("模板列表失败");
        }
    }

    @PreAuthorize("@ss.hasPermi('right-hand-config:right-hand-config:edit')")
    @Log(title = "微信公众号推送测试", businessType = BusinessType.OTHER)
    @PostMapping("/test")
    public AjaxResult test(@RequestBody WechatNotifyTestRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getOpenid())) {
            return AjaxResult.error("OpenID不能为空");
        }
        return success(wechatNotifyService.testSend(request.getOpenid(), request.getEventType()));
    }
}
