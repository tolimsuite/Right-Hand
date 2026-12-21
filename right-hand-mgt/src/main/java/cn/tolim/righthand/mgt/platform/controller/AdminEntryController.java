package cn.tolim.righthand.mgt.platform.controller;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.annotation.Anonymous;
import cn.tolim.righthand.communal.core.controller.BaseController;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.AjaxResult;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping(API_PATH + "/adminEntry")
public class AdminEntryController extends BaseController {

    private static final String CATEGORY = "admin_entry";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_CODE = "access_code";

    @Autowired
    private IRightHandConfigService rightHandConfigService;

    @Autowired
    private cn.tolim.righthand.mgt.platform.security.IpRateLimitGuard ipRateLimitGuard;

    @Anonymous
    @GetMapping("/status")
    public AjaxResult status() {
        AjaxResult r = AjaxResult.success();
        r.put("enabled", readEnabled());
        return r;
    }

    @Anonymous
    @PostMapping("/verify")
    public AjaxResult verify(@RequestBody(required = false) VerifyRequest body) {
        AjaxResult r = AjaxResult.success();
        if (!ipRateLimitGuard.allowByConfig("admin_entry_verify", "admin_entry", "rate_limit_per_min", 10)) {
            r.put("valid", false);
            return r;
        }
        if (!readEnabled()) {
            r.put("valid", true);
            return r;
        }
        String input = Objects.isNull(body) ? null : body.getCode();
        String real = readCode();
        boolean valid = StrUtil.isNotBlank(real) && real.equals(StrUtil.trimToEmpty(input));
        r.put("valid", valid);
        return r;
    }

    private boolean readEnabled() {
        try {
            String v = rightHandConfigService.getConfigValue(CATEGORY, KEY_ENABLED);
            return "true".equalsIgnoreCase(v) || "Y".equalsIgnoreCase(v) || "1".equals(v);
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.platform.controller.admin_entry_controller.1", e.getMessage()));
            return false;
        }
    }

    private String readCode() {
        try {
            return rightHandConfigService.getConfigValue(CATEGORY, KEY_CODE);
        } catch (Exception e) {
            return null;
        }
    }

    public static class VerifyRequest {
        private String code;

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }
    }
}
