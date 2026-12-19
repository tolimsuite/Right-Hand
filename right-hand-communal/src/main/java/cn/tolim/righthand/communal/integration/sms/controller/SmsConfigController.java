package cn.tolim.righthand.communal.integration.sms.controller;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.sms.core.SmsTemplateFactory;
import cn.tolim.righthand.communal.integration.sms.dto.SmsTestRequest;
import cn.tolim.righthand.communal.integration.sms.entity.SmsResult;
import cn.tolim.righthand.support.result.AjaxResult;
import cn.tolim.righthand.support.util.LogSanitizer;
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
@RequestMapping("/sms/config")
@RequiredArgsConstructor
public class SmsConfigController {

    private final SmsTemplateFactory smsTemplateFactory;

    @PreAuthorize("@ss.hasPermi('sms:config:refresh')")
    @PostMapping("/refresh")
    public AjaxResult refresh() {
        smsTemplateFactory.refresh();
        return AjaxResult.success();
    }

    @PreAuthorize("@ss.hasPermi('sms:config:query')")
    @GetMapping("/current")
    public AjaxResult getCurrentConfig() {
        Map<String, String> config = smsTemplateFactory.getCurrentConfig();
        return AjaxResult.success(config);
    }

    @PreAuthorize("@ss.hasPermi('sms:config:refresh')")
    @PostMapping("/testSend")
    public AjaxResult testSend(@RequestBody SmsTestRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getPhone())) {
            return AjaxResult.error("手机号必填");
        }
        String code = StrUtil.isBlank(request.getCode())
                ? RandomUtil.randomNumbers(6)
                : request.getCode().trim();
        try {
            SmsResult result = smsTemplateFactory.sendCode(request.getPhone().trim(), code);
            if (!Objects.isNull(result) && result.isSuccess()) {
                return AjaxResult.success(StrUtil.blankToDefault(result.getMessage(), "发送已受理"), result);
            }
            log.info("短信测试发送失败: phone={}, result={}", LogSanitizer.maskPhone(request.getPhone()), result);
            return AjaxResult.error(!Objects.isNull(result) ? result.getMessage() : "发送失败", result);
        } catch (Exception e) {
            log.error(
                    "短信测试发送异常: phone={}, exception={}",
                    LogSanitizer.maskPhone(request.getPhone()),
                    e.getClass().getSimpleName());
            return AjaxResult.error("发送异常");
        }
    }
}
